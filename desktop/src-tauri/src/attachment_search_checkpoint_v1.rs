//! Attempt-owned, device-local normalized evidence. Never export or store raw provider bodies.
use crate::desktop_ordinary_chat_v1::Failure;
use crate::retrieval_budget_v1::Budget;
use serde::{Deserialize, Serialize};
#[derive(Clone, Serialize, Deserialize)]
pub struct Entry {
    pub text: String,
    pub footer: String,
    pub model: String,
    pub created_at: i64,
    pub invocation: String,
}
pub trait Cache {
    fn budget(&self) -> Budget;
    fn observation(&mut self, _id:&str, _model:&str) -> Result<Option<String>, Failure> { Ok(Option::None) }
    fn retain_observation(&mut self, _id:&str, _value:Entry) -> Result<(), Failure> { Ok(()) }
    fn set_budget(&mut self, _: Budget) {}
    fn get(&mut self, item: &str) -> Result<Option<Entry>, Failure>;
    fn put(&mut self, item: &str, value: Entry) -> Result<(), Failure>;
    fn reused(&mut self, _id:&str, _entry:&Entry) {}
    fn coverage(&mut self, _planned: usize, _covered: usize) -> Result<(), Failure> {
        Ok(())
    }
}
#[cfg(test)]
pub struct None;
#[cfg(test)]
impl Cache for None {
    fn budget(&self) -> Budget { Budget { granted:70_000,..Default::default() } }
    fn get(&mut self, _: &str) -> Result<Option<Entry>, Failure> {
        Ok(std::option::Option::None)
    }
    fn put(&mut self, _: &str, _: Entry) -> Result<(), Failure> {
        Ok(())
    }
}
#[cfg(test)]
pub struct Callbacks<L, S, C> {
    pub load: L,
    pub save: S,
    pub coverage: C,
}
#[cfg(test)]
impl<L, S, C> Cache for Callbacks<L, S, C>
where
    L: FnMut(&str) -> Result<Option<Entry>, Failure>,
    S: FnMut(&str, Entry) -> Result<(), Failure>,
    C: FnMut(usize, usize) -> Result<(), Failure>,
{
    fn budget(&self) -> Budget { Budget { granted:70_000,..Default::default() } }
    fn get(&mut self, item: &str) -> Result<Option<Entry>, Failure> {
        (self.load)(item)
    }
    fn put(&mut self, item: &str, value: Entry) -> Result<(), Failure> {
        (self.save)(item, value)
    }
    fn coverage(&mut self, planned: usize, covered: usize) -> Result<(), Failure> {
        (self.coverage)(planned, covered)
    }
}
// Flush accepted evidence and the per-message display snapshot in the same transaction.
pub struct BatchCache<L, C> {
    pub load:L,
    pub commit:C,
    pub budget:Budget,
    pub continuing:bool,
    pub pending:Vec<(String,Entry,bool)>,
}
impl<L,C> Cache for BatchCache<L,C>
where
    L:FnMut(&str)->Result<Option<Entry>,Failure>,
    C:FnMut(usize,usize,&[(String,Entry,bool)],&Budget)->Result<(),Failure>,
{
    fn budget(&self) -> Budget {self.budget.clone()}
    fn observation(&mut self, id:&str, model:&str) -> Result<Option<String>, Failure> {
        if !self.continuing {return Ok(Option::None)}
        self.get(id)?.filter(|v|v.model==model && !v.text.trim().is_empty() && v.text.chars().count()<=32768 &&
            (0..=crate::system_now_millis()).contains(&v.created_at))
            .map(|v|Some(v.text)).ok_or(Failure::Explicit{code:"LOCAL_SEARCH_REUSE_UNAVAILABLE",http_status:Option::None})
    }
    fn retain_observation(&mut self, id:&str, value:Entry) -> Result<(), Failure> {
        self.put(id,value)
    }
    fn set_budget(&mut self, value:Budget) {self.budget=value;}
    fn get(&mut self,id:&str)->Result<Option<Entry>,Failure> {(self.load)(id)}
    fn put(&mut self,id:&str,value:Entry)->Result<(),Failure> {
        self.pending.push((id.to_owned(),value,false));
        Ok(())
    }
    fn reused(&mut self,id:&str,value:&Entry) {
        self.pending.push((id.to_owned(),value.clone(),true));
    }
    fn coverage(&mut self,planned:usize,covered:usize)->Result<(),Failure> {
        (self.commit)(planned,covered,&self.pending,&self.budget)?;
        self.pending.clear();
        Ok(())
    }
}

pub fn load_budget(c:&rusqlite::Connection, attempt:&str, key:&str) -> Result<Option<(String,Budget)>,String> {
    let mut query=c.prepare("SELECT scope_fingerprint,evidence_json FROM desktop_attachment_search_checkpoints WHERE attempt_id=?1 AND item_id=?2")
        .map_err(|_|"无法读取检索预算")?;
    let mut rows=query.query(rusqlite::params![attempt,key]).map_err(|_|"无法读取检索预算")?;
    let Some(row)=rows.next().map_err(|_|"无法读取检索预算")? else {return Ok(Option::None)};
    let scope:String=row.get(0).map_err(|_|"检索预算身份无效")?;
    let value:String=row.get(1).map_err(|_|"检索预算记录无效")?;
    let mut budget:Budget=serde_json::from_str(&value).map_err(|_|"检索预算记录损坏")?;
    budget.add(0)?;
    if rows.next().map_err(|_|"无法读取检索预算")?.is_some() {return Err("检索预算记录冲突".into());}
    Ok(Some((scope,budget)))
}

pub fn migrate(c: &rusqlite::Connection) -> Result<(), String> {
    c.execute_batch("CREATE TABLE IF NOT EXISTS desktop_attachment_search_checkpoints(attempt_id TEXT NOT NULL,scope_fingerprint TEXT NOT NULL,item_id TEXT NOT NULL,evidence_json TEXT NOT NULL,PRIMARY KEY(attempt_id,scope_fingerprint,item_id),FOREIGN KEY(attempt_id) REFERENCES desktop_ordinary_chat_attempts(attempt_id) ON DELETE CASCADE);").map_err(|_|"核验检查点迁移失败".into())
}
pub fn fingerprint(value: &str) -> String {
    use sha2::Digest;
    format!("{:x}", sha2::Sha256::digest(value.as_bytes()))
}
pub fn time_sensitive(query:&str) -> bool {
    static VOLATILE:std::sync::OnceLock<regex::Regex>=std::sync::OnceLock::new();
    VOLATILE.get_or_init(||regex::Regex::new(
        r"当前|最新|实时|今日|今天|现在|股价|汇率|收益率|天气|气温|价格|(?i:\b(?:today|current(?:ly)?|latest|real[ -]?time|right now|live price|weather)\b)"
    ).unwrap()).is_match(query)
}
pub fn fresh(entry: &Entry, model: &str, query: &str, now: i64) -> bool {
    (0..=now).contains(&entry.created_at)
        && entry.model == model
        && !time_sensitive(query)
        && !entry.invocation.is_empty()
        && entry.text.len() <= 32768
        && entry.footer.len() <= 32768
}

/// Receipt rows are device-local. The exchange supplies identity and pricing only.
pub fn display_receipts(
    connection: &rusqlite::Connection,
    workspace: &str,
    exchange: &serde_json::Value,
) -> rusqlite::Result<std::collections::HashMap<String,serde_json::Value>> {
    use serde_json::json;
    let mut results=std::collections::HashMap::new();
    let mut attempts=connection.prepare(
        "SELECT a.attempt_id,substr(r.item_id,9),a.conversation_id,r.evidence_json,r.scope_fingerprint
         FROM desktop_ordinary_chat_attempts a JOIN desktop_attachment_search_checkpoints r
         ON r.attempt_id=a.attempt_id AND r.item_id LIKE 'receipt/%' WHERE a.workspace_id=?1
         UNION ALL
         SELECT a.attempt_id,a.assistant_message_id,a.conversation_id,s.title,NULL
         FROM desktop_ordinary_chat_attempts a LEFT JOIN desktop_ordinary_chat_context_sources s
         ON s.attempt_id=a.attempt_id AND s.source_id='attachment-search-coverage-v2'
         WHERE a.workspace_id=?1 AND NOT EXISTS (SELECT 1 FROM desktop_attachment_search_checkpoints r
           WHERE r.attempt_id=a.attempt_id AND r.item_id='receipt/'||a.assistant_message_id)")?;
    let mut items=connection.prepare(
        "SELECT scope_fingerprint,item_id,evidence_json FROM desktop_attachment_search_checkpoints
         WHERE attempt_id=?1 AND ((?2='' AND item_id GLOB 'A[0-9]*') OR
         (?2!='' AND substr(item_id,1,length(?2))=?2)) ORDER BY length(item_id),item_id")?;
    let messages = exchange["conversations"].as_array().into_iter().flatten()
        .flat_map(|c| c["messages"].as_array().into_iter().flatten().filter_map(move |m|
            Some(((c["id"].as_str()?,m["id"].as_str()?),m))))
        .collect::<std::collections::HashMap<_,_>>();
    let mut rows=attempts.query([workspace])?;
    while let Some(row)=rows.next()? {
        let attempt:String=row.get(0)?;
        let assistant:String=row.get(1)?;
        let conversation:String=row.get(2)?;
        let Some(message)=messages.get(&(conversation.as_str(),assistant.as_str())) else {continue};
        let prefix=format!("{attempt}-retrieval-");
        let mut scope:Option<String>=row.get(4)?;
        let display=if scope.is_some() {format!("display/{assistant}/")} else {String::new()};
        let coverage=row.get::<_,Option<String>>(3)?.and_then(|title| {
            let (a,b)=title.strip_suffix("项检索结果")?.split_once('/')?;
            let (covered,planned)=(a.parse::<usize>().ok()?,b.parse::<usize>().ok()?);
            (planned>0 && covered<=planned).then_some((covered,planned))
        });
        let mut calls=message["accountingCalls"].as_array().into_iter().flatten()
            .filter(|c|c["role"]=="RETRIEVAL" && c["callId"].as_str().is_some_and(|id|id.starts_with(&prefix)))
            .collect::<Vec<_>>();
        if calls.is_empty() && display.is_empty() {continue}
        if coverage.is_none() && message["delivery"]=="COMPLETE" {continue}
        calls.sort_by_key(|call| call["occurredAtMs"].as_i64().unwrap_or_default());
        let current=calls.len();
        if !display.is_empty() {
            for ((cid,mid),other) in &messages {
                if *cid!=conversation || *mid==assistant {continue}
                calls.extend(other["accountingCalls"].as_array().into_iter().flatten().filter(|c|
                    c["role"]=="RETRIEVAL" && c["callId"].as_str().is_some_and(|id|id.starts_with(&prefix))));
            }
        }
        let mut groups=vec![Vec::new();calls.len()];
        let mut evidence=Vec::new();
        let mut records=items.query(rusqlite::params![attempt,display])?;
        while let Some(record)=records.next()? {
            let fingerprint:String=record.get(0)?;
            let item:String=record.get(1)?;
            let Some(id)=item.strip_prefix(&display) else {continue};
            if !id.strip_prefix('A').is_some_and(|n|n.parse::<usize>().is_ok_and(|v|v>0)){continue}
            let Ok(entry)=serde_json::from_str::<Entry>(&record.get::<_,String>(2)?) else {continue};
            if scope.as_ref().is_some_and(|s|s!=&fingerprint) {
                evidence.clear();
                groups.iter_mut().for_each(Vec::clear);
                break
            }
            scope=Some(fingerprint);
            let suffix=format!("-{}",crate::sha256(entry.invocation.as_bytes()));
            if entry.text.len()>32768 || entry.footer.len()>32768 || entry.invocation.is_empty() {continue}
            let Some(index)=calls.iter().position(|c|c["status"]=="FINAL_MEASURED" && c["requestedModelId"]==entry.model &&
                c["actualModelId"]==entry.model && c["callId"].as_str().is_some_and(|v|v.ends_with(&suffix))) else {continue};
            let Some(text)=entry.text.strip_prefix(&format!("{id} ")) else {continue};
            let urls=text.lines().filter_map(|line|line.strip_prefix("来源：")).collect::<Vec<_>>();
            if !urls.is_empty() && urls.iter().all(|url|
                crate::attachment_web_search_v1::public_url(url).as_deref()==Some(*url)
                && entry.footer.contains(&format!("]({url})"))) {
                evidence.push(text.to_owned());
                groups[index].push((id.to_owned(),entry.text));
            }
        }
        let contiguous=groups.iter().flatten().filter_map(|(id,_)|id[1..].parse::<usize>().ok()).collect::<std::collections::BTreeSet<_>>();
        let remaining=coverage.filter(|(n,total)| *n<*total && *n==contiguous.len() && *total<=100000)
            .map(|(_,total)|format!("待确认范围 {}",(1..=total).filter(|id|!contiguous.contains(id)).map(|id|format!("A{id}")).collect::<Vec<_>>().join("、")));
        let mut batches=Vec::new();
        for (index,group) in groups.iter().enumerate() {
            if index>=current && group.is_empty() {continue}
            let call=calls[index];
            batches.push(json!({"callId":call["callId"],"reused":index>=current,
                "ids":group.iter().map(|v|&v.0).collect::<Vec<_>>(),
                "evidence":group.iter().map(|v|&v.1).collect::<Vec<_>>(),
                "chargeMicros":call["chargeMicros"],"currencyCode":call["currencyCode"],"costSource":call["costSource"]}));
        }
        let balance=load_budget(connection,&attempt,&format!("balance/{assistant}")).ok().flatten()
            .filter(|(key,_)|scope.as_ref()==Some(key)).map(|(_,b)|b);
        results.insert(assistant,json!({"budget":balance.as_ref().map(Budget::summary),
            "pauseReason":balance.as_ref().map(|b|&b.pause_reason),
            "canSearch":balance.as_ref().is_some_and(Budget::can_search),
            "uncertain":balance.as_ref().is_some_and(|b|b.uncertain),
            "minimumExtra":balance.as_ref().map(Budget::minimum_extra),
            "grantedMicros":balance.as_ref().map(|b|b.granted),"covered":coverage.map(|c|c.0),"planned":coverage.map(|c|c.1),"evidence":evidence,"batches":batches,"remaining":remaining}));
    }
    Ok(results)
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn forward_migration_and_checkpoint_reopen_preserve_attempt_and_old_receipts() {
        let root = tempfile::tempdir().unwrap();
        let path = root.path().join("workspace.db");
        let c = rusqlite::Connection::open(&path).unwrap();
        c.execute_batch("PRAGMA foreign_keys=ON;CREATE TABLE desktop_ordinary_chat_attempts(attempt_id TEXT PRIMARY KEY,disclosure_version TEXT);INSERT INTO desktop_ordinary_chat_attempts VALUES('old','normal-chat-relay-search-v2');").unwrap();
        migrate(&c).unwrap();
        let value = Entry {
            text: "A1 Python在2025年发布\n已核实：公开日期。".into(),
            footer: "- [官方](https://example.org/)".into(),
            model: "gpt-6.1-sol".into(),
            created_at: 1000,
            invocation: "call-original".into(),
        };
        c.execute(
            "INSERT INTO desktop_attachment_search_checkpoints VALUES('old','fingerprint','A1',?1)",
            [serde_json::to_string(&value).unwrap()],
        )
        .unwrap();
        drop(c);
        let c = rusqlite::Connection::open(&path).unwrap();
        let json: String = c
            .query_row(
                "SELECT evidence_json FROM desktop_attachment_search_checkpoints",
                [],
                |r| r.get(0),
            )
            .unwrap();
        let row: Entry = serde_json::from_str(&json).unwrap();
        assert!(fresh(&row, "gpt-6.1-sol", "Python日期", 1001));
        assert!(fresh(&row, "gpt-6.1-sol", "Python日期", 86_401_001));
        assert!(!fresh(&row, "gpt-6-astra", "Python日期", 1001));
        assert!(!fresh(&row, "gpt-6.1-sol", "最新股价", 1001));
        assert!(time_sensitive("Please check the latest figure"));
        let old: String = c
            .query_row(
                "SELECT disclosure_version FROM desktop_ordinary_chat_attempts",
                [],
                |r| r.get(0),
            )
            .unwrap();
        assert_eq!(old, "normal-chat-relay-search-v2");
    }
}
