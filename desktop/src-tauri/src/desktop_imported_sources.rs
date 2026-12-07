//! Restore only browser URLs authored in the retained ChatGPT export metadata.
use serde::Serialize;
use serde_json::Value;
use std::{
    collections::{BTreeMap, VecDeque},
    fs::{self, File},
    io::Read,
    path::PathBuf,
    sync::{LazyLock, Mutex},
    time::SystemTime,
};
use zip::ZipArchive;

const MAX_SOURCES: usize = 48;
const MAX_REFERENCES: usize = 16;
const MAX_LINKS_PER_REFERENCE: usize = 4;

#[derive(Clone, Debug, Eq, PartialEq, Serialize)]
pub(crate) struct Source {
    href: String,
    label: String,
}

#[derive(Default, Eq, PartialEq)]
struct MessageSources {
    by_reference: BTreeMap<String, Vec<Source>>,
    reply_sources: Vec<Source>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub(crate) struct ResolvedSources {
    sources: Vec<Source>,
    reply_wide: bool,
}

pub(crate) struct VerifiedImport {
    pub path: PathBuf,
    pub sha256: String,
    pub byte_count: u64,
    pub source_message_id: String,
}

#[derive(Eq, PartialEq)]
struct Package {
    path: PathBuf,
    sha256: String,
    byte_count: u64,
    modified: SystemTime,
}

#[derive(Default)]
struct Cache {
    verified: VecDeque<Package>,
    messages: VecDeque<(String, String, MessageSources)>,
}

static CACHE: LazyLock<Mutex<Cache>> = LazyLock::new(|| Mutex::new(Cache::default()));

pub(crate) fn valid_reference(value: &str) -> bool {
    let Some(suffix) = value.strip_prefix("turn") else {
        return false;
    };
    value.len() <= 127
        && suffix.as_bytes().first().is_some_and(u8::is_ascii_digit)
        && suffix.as_bytes().last().is_some_and(u8::is_ascii_digit)
        && suffix
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || matches!(byte, b'_' | b'-'))
}

pub(crate) fn reference_appears(text: &str, reference: &str) -> bool {
    text.match_indices(reference).any(|(start, _)| {
        let end = start + reference.len();
        let is_identifier =
            |byte: &u8| byte.is_ascii_alphanumeric() || matches!(*byte, b'_' | b'-');
        !(start > 0 && is_identifier(&text.as_bytes()[start - 1]))
            && !text.as_bytes().get(end).is_some_and(is_identifier)
    })
}

fn reference_id(value: &Value) -> Option<String> {
    if let Some(text) = value.as_str() {
        return valid_reference(text).then(|| text.to_owned());
    }
    let turn = value.get("turn_index")?.as_u64()?;
    let kind = value.get("ref_type")?.as_str()?;
    let index = value.get("ref_index")?.as_u64()?;
    let id = format!("turn{turn}{kind}{index}");
    valid_reference(&id).then_some(id)
}

fn entries(value: Option<&Value>) -> &[Value] {
    value
        .and_then(Value::as_array)
        .map(Vec::as_slice)
        .unwrap_or(&[])
}

fn unique_source(sources: &mut Vec<Source>, source: Source) {
    if sources.len() < MAX_SOURCES && !sources.iter().any(|item| item.href == source.href) {
        sources.push(source);
    }
}

fn read_source(node: &Value, result: &mut MessageSources) {
    let Some(address) = node
        .get("url")
        .and_then(Value::as_str)
        .filter(|text| text.len() <= 4096)
    else {
        return;
    };
    let Ok(url) = crate::validated_desktop_source_link(address) else {
        return;
    };
    let label = node
        .get("title")
        .or_else(|| node.get("attribution"))
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim()
        .chars()
        .take(240)
        .collect();
    let source = Source {
        href: url.to_string(),
        label,
    };
    unique_source(&mut result.reply_sources, source.clone());
    for reference in node
        .get("ref")
        .into_iter()
        .chain(node.get("ref_id"))
        .chain(entries(node.get("refs")).iter().take(MAX_REFERENCES))
        .filter_map(reference_id)
    {
        if result.by_reference.len() < 128 || result.by_reference.contains_key(&reference) {
            let links = result.by_reference.entry(reference).or_default();
            if links.len() < MAX_LINKS_PER_REFERENCE {
                unique_source(links, source.clone());
            }
        }
    }
}

fn from_metadata(metadata: &Value) -> MessageSources {
    let mut result = MessageSources::default();
    for reference in entries(metadata.get("content_references")).iter().take(256) {
        read_source(reference, &mut result);
        for slot in ["items", "fallback_items", "sources"] {
            for item in entries(reference.get(slot)).iter().take(MAX_SOURCES) {
                read_source(item, &mut result);
            }
        }
    }
    for group in entries(metadata.get("search_result_groups"))
        .iter()
        .take(64)
    {
        for item in entries(group.get("entries")).iter().take(MAX_SOURCES) {
            read_source(item, &mut result);
        }
    }
    result
}

impl MessageSources {
    fn resolve(&self, ids: &[String]) -> ResolvedSources {
        let mut sources = Vec::new();
        for source in ids
            .iter()
            .filter_map(|id| self.by_reference.get(id))
            .flatten()
        {
            unique_source(&mut sources, source.clone());
        }
        let reply_wide = ids.iter().any(|id| !self.by_reference.contains_key(id))
            && !self.reply_sources.is_empty();
        if reply_wide {
            for source in &self.reply_sources {
                unique_source(&mut sources, source.clone());
            }
        }
        ResolvedSources {
            sources,
            reply_wide,
        }
    }
}

fn package_message_sources(package: &Package, message_id: &str) -> Result<MessageSources, String> {
    let file =
        File::open(&package.path).map_err(|_| crate::json_error("留存的 ChatGPT 导出不可读"))?;
    let mut archive =
        ZipArchive::new(file).map_err(|_| crate::json_error("留存的 ChatGPT 导出格式无效"))?;
    if archive.len() > crate::P6K_ZIP_MAX_ENTRIES {
        return Err(crate::json_error("ChatGPT 来源包条目超限"));
    }
    let mut message_sources = None;
    let mut decompressed = 0u64;
    let quoted_id =
        serde_json::to_string(message_id).map_err(|_| crate::json_error("来源消息身份无效"))?;
    let id = quoted_id.as_bytes();
    for index in 0..archive.len() {
        let entry = archive
            .by_index(index)
            .map_err(|_| crate::json_error("来源包条目不可读"))?;
        if entry.is_dir() || !crate::p6k_chatgpt_conversation_entry(entry.name()) {
            continue;
        }
        let length = entry.size();
        decompressed = decompressed.saturating_add(length);
        if length > crate::P6K_ZIP_MAX_ENTRY_BYTES
            || decompressed > crate::P6K_CHATGPT_ZIP_MAX_BYTES
        {
            return Err(crate::json_error("ChatGPT 会话分片超限"));
        }
        let mut bytes = Vec::with_capacity(length as usize);
        entry
            .take(length + 1)
            .read_to_end(&mut bytes)
            .map_err(|_| crate::json_error("来源会话分片不可读"))?;
        if bytes.len() as u64 != length {
            return Err(crate::json_error("来源会话分片长度不符"));
        }
        // Most shards do not contain this message. Inspect metadata only after
        // locating the exact official mapping key, without touching media entries.
        if !bytes
            .iter()
            .enumerate()
            .any(|(index, byte)| *byte == b'"' && bytes[index..].starts_with(id))
        {
            continue;
        }
        let envelope: Value = serde_json::from_slice(&bytes)
            .map_err(|_| crate::json_error("ChatGPT 来源会话无效"))?;
        let conversations = envelope
            .as_array()
            .map(Vec::as_slice)
            .unwrap_or_else(|| std::slice::from_ref(&envelope));
        for conversation in conversations {
            let Some(message) = conversation
                .get("mapping")
                .and_then(|nodes| nodes.get(message_id))
                .and_then(|node| node.get("message"))
            else {
                continue;
            };
            if message.pointer("/author/role").and_then(Value::as_str) != Some("assistant") {
                continue;
            }
            let found = message
                .get("metadata")
                .map(from_metadata)
                .unwrap_or_default();
            if message_sources
                .as_ref()
                .is_some_and(|known| known != &found)
            {
                return Err(crate::json_error("原包中的同一消息有不同来源记录"));
            }
            message_sources = Some(found);
        }
    }
    Ok(message_sources.unwrap_or_default())
}

pub(crate) fn resolve_import(
    import: VerifiedImport,
    refs: &[String],
) -> Result<ResolvedSources, String> {
    let metadata =
        fs::metadata(&import.path).map_err(|_| crate::json_error("留存的 ChatGPT 导出不可读"))?;
    if !metadata.is_file()
        || metadata.len() != import.byte_count
        || import.byte_count > crate::P6K_CHATGPT_ZIP_MAX_BYTES
    {
        return Err(crate::json_error("留存的 ChatGPT 导出长度与导入回执不符"));
    }
    let modified = metadata
        .modified()
        .map_err(|_| crate::json_error("留存的 ChatGPT 导出状态不可读"))?;
    let package = Package {
        path: import.path,
        sha256: import.sha256,
        byte_count: import.byte_count,
        modified,
    };
    let mut cache = CACHE
        .lock()
        .map_err(|_| crate::json_error("来源读取暂不可用"))?;
    if !cache.verified.contains(&package) {
        if crate::sha256_file(&package.path)? != package.sha256 {
            return Err(crate::json_error("留存的 ChatGPT 导出与导入回执不符"));
        }
        if cache.verified.len() == 4 {
            cache.verified.pop_front();
        }
        cache.verified.push_back(Package {
            path: package.path.clone(),
            sha256: package.sha256.clone(),
            byte_count: package.byte_count,
            modified: package.modified,
        });
    }
    if let Some((_, _, sources)) = cache
        .messages
        .iter()
        .find(|(sha, id, _)| sha == &package.sha256 && id == &import.source_message_id)
    {
        return Ok(sources.resolve(refs));
    }
    let sources = package_message_sources(&package, &import.source_message_id)?;
    let resolved = sources.resolve(refs);
    if cache.messages.len() == 24 {
        cache.messages.pop_front();
    }
    cache
        .messages
        .push_back((package.sha256, import.source_message_id, sources));
    Ok(resolved)
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn exact_citations_select_only_authored_addresses_and_reply_lookup_is_distinct() {
        let metadata = json!({
            "content_references": [{"items":[
                {"title":"Exact","url":"https://one.example/page?a=1&b=2","refs":[{"turn_index":4,"ref_type":"search","ref_index":4}]},
                {"title":"Ref","url":"https://two.example/docs","refs":["turn7view0"]},
                {"url":"javascript:alert(1)","refs":["turn9search0"]},
                {"url":"https://user@three.example/","refs":["turn9search1"]}
            ]}],
            "search_result_groups":[{"entries":[{"title":"Additional","url":"https://catalog.example/"}]}]
        });
        let sources = from_metadata(&metadata);
        let exact = sources.resolve(&["turn7view0".into(), "turn4search4".into()]);
        assert!(!exact.reply_wide);
        assert_eq!(
            exact
                .sources
                .iter()
                .map(|s| s.href.as_str())
                .collect::<Vec<_>>(),
            [
                "https://two.example/docs",
                "https://one.example/page?a=1&b=2"
            ]
        );
        let fallback = sources.resolve(&["turn150406search0".into()]);
        assert!(fallback.reply_wide);
        assert_eq!(fallback.sources.len(), 3);
        let mixed = sources.resolve(&["turn7view0".into(), "turn150406search0".into()]);
        assert!(mixed.reply_wide);
        assert_eq!(mixed.sources.len(), 3);
        assert_eq!(mixed.sources[0].href, "https://two.example/docs");
        assert!(!reference_appears("turn4search40", "turn4search4"));
        assert!(reference_appears("来源 turn4search4。", "turn4search4"));
    }
}
