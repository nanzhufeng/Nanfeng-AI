use super::*;

pub(super) fn p6k_dat_mime(header: &[u8]) -> &'static str {
    if header.starts_with(b"\x89PNG\r\n\x1a\n") {
        "image/png"
    } else if header.starts_with(&[0xff, 0xd8, 0xff]) {
        "image/jpeg"
    } else if header.len() >= 12 && &header[..4] == b"RIFF" && &header[8..12] == b"WEBP" {
        "image/webp"
    } else if header.starts_with(b"%PDF-") {
        "application/pdf"
    } else if header.starts_with(b"ID3")
        || (header.len() >= 2 && header[0] == 0xff && header[1] & 0xe0 == 0xe0)
    {
        "audio/mpeg"
    } else if header.len() >= 12 && &header[..4] == b"RIFF" && &header[8..12] == b"WAVE" {
        "audio/wav"
    } else if header.len() >= 12 && &header[4..8] == b"ftyp" && &header[8..12] == b"M4A " {
        "audio/mp4"
    } else if is_mp4_video_iso_bmff(header) {
        "video/mp4"
    } else {
        "application/octet-stream"
    }
}

fn p6k_dat_extension(mime: &str) -> Option<&'static str> {
    match mime {
        "image/png" => Some("png"),
        "image/jpeg" => Some("jpg"),
        "image/webp" => Some("webp"),
        "application/pdf" => Some("pdf"),
        "audio/mpeg" => Some("mp3"),
        "audio/wav" => Some("wav"),
        "audio/mp4" => Some("m4a"),
        "video/mp4" => Some("mp4"),
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" => Some("docx"),
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" => Some("xlsx"),
        "application/vnd.openxmlformats-officedocument.presentationml.presentation" => Some("pptx"),
        "application/zip" => Some("zip"),
        _ => None,
    }
}

fn p6k_verified_official_kind(
    bytes: &[u8],
    entry_name: &str,
    candidate_mime: &str,
    display_name: &str,
    fallback_name: bool,
) -> Option<(&'static str, &'static str)> {
    let extension = if entry_name.to_ascii_lowercase().ends_with(".dat") {
        p6k_dat_extension(candidate_mime).or_else(|| {
            (candidate_mime == "application/octet-stream" && !fallback_name)
                .then(|| display_name.rsplit_once('.').map(|(_, ext)| ext))
                .flatten()
        })
    } else {
        entry_name.rsplit_once('.').map(|(_, ext)| ext)
    };
    let kind = desktop_attachment_kind(bytes, extension).or_else(|| {
        // Official opaque .dat entries can lack a typed display name. Probe only the
        // existing content-verifying Office/archive owner after the full entry hash is
        // checked; never override an explicit (possibly spoofed) extension.
        (entry_name.to_ascii_lowercase().ends_with(".dat")
            && candidate_mime == "application/octet-stream"
            && extension.is_none())
        .then(|| {
            ["docx", "xlsx", "pptx", "zip"]
                .into_iter()
                .find_map(|ext| desktop_attachment_kind(bytes, Some(ext)))
        })
        .flatten()
    })?;
    (candidate_mime == "application/octet-stream" || candidate_mime == kind.0).then_some(kind)
}

fn p6k_entry_for_pointer(pointer: &str) -> Option<String> {
    let raw = pointer
        .strip_prefix("file-service://")
        .or_else(|| pointer.strip_prefix("sediment://"))
        .unwrap_or(pointer);
    let id = raw.strip_suffix(".dat").unwrap_or(raw);
    (!id.is_empty()
        && id != "."
        && id != ".."
        && id.len() <= 200
        && id
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || matches!(byte, b'.' | b'_' | b'-')))
    .then(|| format!("{id}.dat"))
}

#[derive(Clone, Debug, PartialEq, Eq)]
struct P6kOfficialOccurrence {
    source_conversation_id: String,
    source_message_id: String,
    entry_name: String,
    display_name: String,
    fallback_name: bool,
    present: bool,
}

fn p6k_official_occurrences_with_owners(
    bytes: &[u8],
    present_entries: &BTreeSet<String>,
    mut message_owners: Option<&mut BTreeMap<String, BTreeSet<String>>>,
) -> Result<Vec<P6kOfficialOccurrence>, String> {
    validate_chatgpt_json_depth(bytes, P6K_CHATGPT_ZIP_MAX_JSON_DEPTH)?;
    let root: Value =
        serde_json::from_slice(bytes).map_err(|_| json_error("ChatGPT ZIP 会话 JSON 无效"))?;
    let conversations = root
        .as_array()
        .ok_or_else(|| json_error("ChatGPT ZIP 会话根无效"))?;
    let mut occurrences = Vec::new();
    for conversation in conversations {
        let Some(source_conversation_id) = conversation.get("id").and_then(Value::as_str) else {
            continue;
        };
        if chatgpt_id(source_conversation_id).is_err() {
            continue;
        }
        let Some(mapping) = conversation.get("mapping").and_then(Value::as_object) else {
            continue;
        };
        for (source_message_id, node) in mapping {
            if chatgpt_id(source_message_id).is_err() {
                continue;
            }
            let Some(message) = node.get("message").filter(|value| !value.is_null()) else {
                continue;
            };
            if let Some(owners) = message_owners.as_deref_mut() {
                owners
                    .entry(source_message_id.clone())
                    .or_default()
                    .insert(source_conversation_id.to_owned());
            }
            let mut entries = BTreeMap::<String, (String, bool)>::new();
            if let Some(attachments) = message
                .get("metadata")
                .and_then(|value| value.get("attachments"))
                .and_then(Value::as_array)
            {
                for attachment in attachments {
                    let pointer = attachment
                        .get("id")
                        .and_then(Value::as_str)
                        .or_else(|| attachment.get("name").and_then(Value::as_str));
                    let Some(entry_name) = pointer.and_then(p6k_entry_for_pointer) else {
                        continue;
                    };
                    let official_name = attachment
                        .get("name")
                        .and_then(Value::as_str)
                        .map(|name| {
                            name.rsplit(['/', '\\'])
                                .next()
                                .unwrap_or("")
                                .chars()
                                .filter(|ch| !ch.is_control())
                                .take(160)
                                .collect::<String>()
                        })
                        .filter(|name| !name.trim().is_empty());
                    let fallback_name = official_name.is_none();
                    let display_name = official_name.unwrap_or_else(|| {
                        format!("ChatGPT 导入附件-{}", entry_name.trim_end_matches(".dat"))
                    });
                    entries
                        .entry(entry_name)
                        .or_insert((display_name, fallback_name));
                }
            }
            if let Some(parts) = message
                .get("content")
                .and_then(|value| value.get("parts"))
                .and_then(Value::as_array)
            {
                for part in parts {
                    let pointer = part
                        .get("asset_pointer")
                        .and_then(Value::as_str)
                        .or_else(|| {
                            part.get("audio_asset_pointer")
                                .and_then(|value| value.get("asset_pointer"))
                                .and_then(Value::as_str)
                        });
                    if let Some(entry_name) = pointer
                        .and_then(p6k_entry_for_pointer)
                        .filter(|name| present_entries.contains(name))
                    {
                        entries.entry(entry_name.clone()).or_insert_with(|| {
                            (
                                format!("ChatGPT 导入附件-{}", entry_name.trim_end_matches(".dat")),
                                true,
                            )
                        });
                    }
                }
            }
            for (entry_name, (display_name, fallback_name)) in entries {
                occurrences.push(P6kOfficialOccurrence {
                    source_conversation_id: source_conversation_id.to_owned(),
                    source_message_id: source_message_id.to_owned(),
                    present: present_entries.contains(&entry_name),
                    entry_name,
                    display_name,
                    fallback_name,
                });
            }
        }
    }
    Ok(occurrences)
}

impl DesktopWorkspaceStore {
    pub(super) fn link_p6k_zip_official_assets(&self, task_id: &str) -> Result<(), String> {
        let mut connection = self.connection()?;
        let (workspace_id, provider, storage_key, package_hash): (String, String, String, String) = connection
            .query_row("SELECT workspace_id,provider,storage_key,package_hash FROM p6k_zip_import_tasks WHERE id=?1", [task_id], |row| Ok((row.get(0)?, row.get(1)?, row.get(2)?, row.get(3)?)))
            .map_err(|_| json_error("ZIP 官方附件任务不存在"))?;
        if provider != "CHATGPT" {
            return Ok(());
        }
        if !is_stable_id(task_id)
            || storage_key != format!("p6k-zip-import-assets/{task_id}/package.zip")
        {
            return Err(json_error("ZIP 官方附件私有路径无效"));
        }
        let assets = connection.prepare("SELECT ordinal,entry_name,sha256,byte_count,mime_type,status FROM p6k_zip_import_asset_candidates WHERE task_id=?1")
            .map_err(|_| json_error("ZIP 官方附件候选不可读"))?
            .query_map([task_id], |row| Ok((row.get::<_,i64>(0)?,row.get::<_,String>(1)?,row.get::<_,String>(2)?,row.get::<_,u64>(3)?,row.get::<_,String>(4)?,row.get::<_,String>(5)?)))
            .map_err(|_| json_error("ZIP 官方附件候选无效"))?
            .collect::<Result<Vec<_>,_>>().map_err(|_| json_error("ZIP 官方附件候选无法回读"))?;
        if assets.is_empty() {
            return Ok(());
        }
        let path = self.root.join(&storage_key);
        if sha256_file(&path)? != package_hash {
            return Err(json_error("ZIP 官方附件包校验失败"));
        }
        let present = assets
            .iter()
            .map(|asset| asset.1.clone())
            .collect::<BTreeSet<_>>();
        let asset_by_entry = assets
            .into_iter()
            .map(|asset| (asset.1.clone(), asset))
            .collect::<BTreeMap<_, _>>();
        let mut zip =
            ZipArchive::new(fs::File::open(&path).map_err(|_| json_error("ZIP 官方附件包不可读"))?)
                .map_err(|_| json_error("ZIP 官方附件包无效"))?;
        let mut occurrences = Vec::new();
        let mut message_owners = BTreeMap::new();
        for index in 0..zip.len() {
            let mut entry = zip
                .by_index(index)
                .map_err(|_| json_error("ZIP 官方会话条目不可读"))?;
            if !entry.is_dir() && p6k_chatgpt_conversation_entry(entry.name()) {
                let mut bytes = Vec::with_capacity(entry.size() as usize);
                entry
                    .read_to_end(&mut bytes)
                    .map_err(|_| json_error("ZIP 官方会话条目无法回读"))?;
                occurrences.extend(p6k_official_occurrences_with_owners(
                    &bytes,
                    &present,
                    Some(&mut message_owners),
                )?);
            }
        }
        if occurrences.is_empty() {
            return Ok(());
        }
        let known_display_names = occurrences
            .iter()
            .filter(|item| !item.fallback_name)
            .map(|item| (item.entry_name.clone(), item.display_name.clone()))
            .collect::<BTreeMap<_, _>>();
        let transaction = connection
            .transaction()
            .map_err(|_| json_error("无法开启 ZIP 官方附件 transaction"))?;
        let exchange_text: String = transaction
            .query_row(
                "SELECT exchange_json FROM workspace_exchange WHERE workspace_id=?1",
                [&workspace_id],
                |row| row.get(0),
            )
            .map_err(|_| json_error("ZIP 官方附件工作区不存在"))?;
        let mut exchange: Value = serde_json::from_str(&exchange_text)
            .map_err(|_| json_error("ZIP 官方附件工作区无效"))?;
        let mut linked_ordinals = BTreeSet::new();
        let mut changed = false;
        for mut occurrence in occurrences {
            if !occurrence.present {
                continue;
            }
            if occurrence.fallback_name {
                if let Some(name) = known_display_names.get(&occurrence.entry_name) {
                    occurrence.display_name = name.clone();
                    occurrence.fallback_name = false;
                }
            }
            let Some((ordinal, entry_name, expected_sha, expected_bytes, expected_mime, status)) =
                asset_by_entry.get(&occurrence.entry_name)
            else {
                continue;
            };
            if status == "MANUAL_LINKED" || !safe_entry(entry_name) || !is_sha256(expected_sha) {
                continue;
            }
            let preferred =
                p6k_chatgpt_graph_id(std::slice::from_ref(&occurrence.source_conversation_id));
            let targets = transaction.prepare(
                "SELECT i.conversation_id,l.local_object_id,l.state,i.source_conversation_id=?4
                 FROM p6k_zip_import_items i JOIN p6k_zip_import_messages m ON m.task_id=i.task_id AND m.item_id=i.id
                 JOIN p6k_zip_official_identity_ledger c ON c.workspace_id=?1 AND c.provider='CHATGPT' AND c.entity_kind='CONVERSATION' AND c.source_object_id=i.source_conversation_id AND c.local_object_id=i.conversation_id AND c.state='IMPORTED'
                 JOIN p6k_zip_official_identity_ledger l ON l.workspace_id=?1 AND l.provider='CHATGPT' AND l.entity_kind='MESSAGE' AND l.parent_source_object_id=i.source_conversation_id AND l.source_object_id=m.source_message_id
                 WHERE i.task_id=?2 AND m.source_message_id=?3 AND i.conversation_id IS NOT NULL AND i.status IN ('COMMITTED','SKIPPED')
                 ORDER BY i.source_conversation_id=?4 DESC LIMIT 2",
            ).map_err(|_| json_error("ZIP 官方目标查找无法准备"))?
            .query_map(params![workspace_id,task_id,occurrence.source_message_id,preferred],
                |row| Ok((row.get::<_,String>(0)?,row.get::<_,String>(1)?,row.get::<_,String>(2)?,row.get::<_,bool>(3)?)),
            ).map_err(|_| json_error("ZIP 官方目标消息无法读取"))?
            .collect::<Result<Vec<_>,_>>().map_err(|_| json_error("ZIP 官方目标消息无效"))?;
            let target_count = targets.len();
            let source_message_is_unique = message_owners
                .get(&occurrence.source_message_id)
                .is_some_and(|owners| owners.len() == 1);
            let Some((conversation_id, message_id, message_state, _)) = targets
                .into_iter()
                .next()
                .filter(|target| target.3 || (target_count == 1 && source_message_is_unique))
            else {
                continue;
            };
            if message_state == "USER_DELETED" {
                continue;
            }
            let occurrence_id = format!("{}::{entry_name}", occurrence.source_message_id);
            let was_user_deleted: i64 = transaction.query_row("SELECT EXISTS(SELECT 1 FROM p6k_zip_official_identity_ledger WHERE workspace_id=?1 AND provider='CHATGPT' AND entity_kind='ATTACHMENT' AND parent_source_object_id=?2 AND source_object_id IN (?3,?4) AND state='USER_DELETED')",params![workspace_id,occurrence.source_conversation_id,occurrence_id,expected_sha],|row|row.get(0)).map_err(|_|json_error("ZIP 官方附件身份无法读取"))?;
            if was_user_deleted != 0 {
                continue;
            }
            let mut entry = zip
                .by_name(entry_name)
                .map_err(|_| json_error("ZIP 官方附件条目不存在"))?;
            if entry.is_dir()
                || entry.size() != *expected_bytes
                || *expected_bytes == 0
                || *expected_bytes > MAX_CONVERSATION_ATTACHMENT_BYTES
            {
                continue;
            }
            let mut bytes = Vec::with_capacity(*expected_bytes as usize);
            entry
                .read_to_end(&mut bytes)
                .map_err(|_| json_error("ZIP 官方附件无法读取"))?;
            if bytes.len() as u64 != *expected_bytes || sha256(&bytes) != *expected_sha {
                return Err(json_error("ZIP 官方附件 hash 不匹配"));
            }
            let Some((mime_type, _)) = p6k_verified_official_kind(
                &bytes,
                entry_name,
                expected_mime,
                &occurrence.display_name,
                occurrence.fallback_name,
            ) else {
                continue;
            };
            if expected_mime == "application/octet-stream" {
                transaction.execute("UPDATE p6k_zip_import_asset_candidates SET mime_type=?3 WHERE task_id=?1 AND ordinal=?2",params![task_id,ordinal,mime_type]).map_err(|_|json_error("ZIP 官方附件类型未保存"))?;
            }
            let attachment_id = format!("attachment-{}", &expected_sha[..24]);
            let prior_exact: Option<(String,String,String)> = transaction.query_row(
                "SELECT state,local_object_id,content_hash FROM p6k_zip_official_identity_ledger WHERE workspace_id=?1 AND provider='CHATGPT' AND entity_kind='ATTACHMENT' AND parent_source_object_id=?2 AND source_object_id=?3",
                params![workspace_id,occurrence.source_conversation_id,occurrence_id],
                |row| Ok((row.get(0)?,row.get(1)?,row.get(2)?)),
            ).optional().map_err(|_|json_error("ZIP 官方 occurrence 无法读取"))?;
            let conversation = exchange
                .get_mut("conversations")
                .and_then(Value::as_array_mut)
                .and_then(|items| {
                    items.iter_mut().find(|item| {
                        item.get("id").and_then(Value::as_str) == Some(conversation_id.as_str())
                    })
                })
                .ok_or_else(|| json_error("ZIP 官方附件会话不存在"))?;
            if conversation.get("deleted").and_then(Value::as_bool) == Some(true) {
                continue;
            }
            let message = conversation
                .get_mut("messages")
                .and_then(Value::as_array_mut)
                .and_then(|items| {
                    items.iter_mut().find(|item| {
                        item.get("id").and_then(Value::as_str) == Some(message_id.as_str())
                    })
                })
                .ok_or_else(|| json_error("ZIP 官方附件目标消息不存在"))?;
            let blocks = message
                .get_mut("blocks")
                .and_then(Value::as_array_mut)
                .ok_or_else(|| json_error("ZIP 官方附件目标 blocks 无效"))?;
            let already_linked = blocks.iter().any(|block| {
                block.get("kind").and_then(Value::as_str) == Some("ASSET_REF")
                    && block
                        .get("asset")
                        .and_then(|asset| asset.get("sha256"))
                        .and_then(Value::as_str)
                        == Some(expected_sha.as_str())
            });
            if let Some((state, local_id, content_hash)) = prior_exact {
                if state != "IMPORTED"
                    || local_id != attachment_id
                    || content_hash != *expected_sha
                    || !already_linked
                {
                    return Err(json_error("ZIP 官方 occurrence 与本地消息不一致"));
                }
                linked_ordinals.insert(*ordinal);
                continue;
            }
            if !already_linked {
                if blocks
                    .iter()
                    .filter(|block| block["kind"] == "ASSET_REF")
                    .count()
                    >= MAX_CONVERSATION_ATTACHMENT_COUNT
                {
                    continue;
                }
                let asset_path = self.root.join("assets").join(expected_sha);
                fs::create_dir_all(self.root.join("assets"))
                    .map_err(|_| json_error("ZIP 官方附件目录无法创建"))?;
                if !asset_path.exists() {
                    let temporary = asset_path.with_extension(format!("{task_id}.part"));
                    fs::write(&temporary, &bytes)
                        .map_err(|_| json_error("ZIP 官方附件私有复制失败"))?;
                    if fs::rename(&temporary, &asset_path).is_err() {
                        let _ = fs::remove_file(temporary);
                        return Err(json_error("ZIP 官方附件私有发布失败"));
                    }
                } else if sha256_file(&asset_path)? != *expected_sha {
                    return Err(json_error("ZIP 官方附件本地资产校验不一致"));
                }
                blocks.push(json!({"kind":"ASSET_REF","ordinal":blocks.len(),"asset":{"id":attachment_id,"mimeType":mime_type,"displayName":occurrence.display_name,"byteCount":expected_bytes,"sha256":expected_sha,"entry":format!("assets/{expected_sha}")}}));
                changed = true;
            }
            let now = local_now_millis();
            transaction.execute("INSERT INTO desktop_attachment_assets(sha256,byte_count,created_at_ms,last_referenced_at_ms,last_unreferenced_at_ms,reference_count) VALUES(?1,?2,?3,NULL,?3,0) ON CONFLICT(sha256) DO NOTHING",params![expected_sha,expected_bytes,now]).map_err(|_|json_error("ZIP 官方资产元数据无法保存"))?;
            transaction.execute("INSERT INTO desktop_conversation_attachments(workspace_id,attachment_id,mime_type,display_name,byte_count,sha256,created_at) VALUES(?1,?2,?3,?4,?5,?6,?7) ON CONFLICT(workspace_id,sha256) DO NOTHING",params![workspace_id,attachment_id,mime_type,occurrence.display_name,expected_bytes,expected_sha,local_now()]).map_err(|_|json_error("ZIP 官方附件元数据无法保存"))?;
            transaction.execute("INSERT INTO p6k_zip_official_identity_ledger(workspace_id,provider,entity_kind,parent_source_object_id,source_object_id,state,local_object_id,content_hash,deletion_reason,revision,updated_at_ms) VALUES(?1,'CHATGPT','ATTACHMENT',?2,?3,'IMPORTED',?4,?5,NULL,1,?6) ON CONFLICT(workspace_id,provider,entity_kind,parent_source_object_id,source_object_id) DO UPDATE SET state='IMPORTED',local_object_id=excluded.local_object_id,content_hash=excluded.content_hash,deletion_reason=NULL,revision=p6k_zip_official_identity_ledger.revision+1,updated_at_ms=excluded.updated_at_ms",params![workspace_id,occurrence.source_conversation_id,occurrence_id,attachment_id,expected_sha,now]).map_err(|_|json_error("ZIP 官方 occurrence 无法保存"))?;
            linked_ordinals.insert(*ordinal);
        }
        if changed {
            let semantic_hash = refresh_exchange_hash(&mut exchange)?;
            validate_exchange(&exchange)?;
            transaction
                .execute(
                    "UPDATE workspace_exchange SET exchange_json=?1 WHERE workspace_id=?2",
                    params![canonical_json(&exchange)?, workspace_id],
                )
                .map_err(|_| json_error("ZIP 官方附件消息未写入"))?;
            self.rebuild_local_search_index(&transaction, &workspace_id, &exchange)?;
            transaction
                .execute(
                    "UPDATE workspaces SET semantic_hash=?1 WHERE id=?2",
                    params![semantic_hash, workspace_id],
                )
                .map_err(|_| json_error("ZIP 官方附件 workspace hash 未写入"))?;
        }
        for ordinal in linked_ordinals {
            transaction.execute("UPDATE p6k_zip_import_asset_candidates SET status='AUTO_LINKED' WHERE task_id=?1 AND ordinal=?2 AND status!='MANUAL_LINKED'",params![task_id,ordinal]).map_err(|_|json_error("ZIP 官方附件状态未写入"))?;
        }
        transaction
            .commit()
            .map_err(|_| json_error("ZIP 官方附件关联未提交"))
    }
}
