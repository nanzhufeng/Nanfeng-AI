#![allow(dead_code)]
#[path = "../src/chat_call_accounting_v1.rs"]
mod chat_call_accounting_v1;
#[path = "../src/usage_ledger_v1.rs"]
mod usage_ledger_v1;
use rusqlite::{params_from_iter,types::Value as SqlValue,Connection};
use serde_json::Value;
use std::{path::{Path,PathBuf},sync::atomic::{AtomicU64,Ordering},time::{SystemTime,UNIX_EPOCH}};
use usage_ledger_v1::{Ledger,Kind};
static SEQUENCE:AtomicU64=AtomicU64::new(0);
const FIXTURE:&str=include_str!("../../tests/fixtures/legacy-independent-search-ledger-v1.json");
const COLUMNS:&str="entry_id,replay_token,execution_id,conversation_id,branch_leaf_message_id,invocation_id,attempt_id,kind,fact_grade,requested_model_id,actual_model_id,input_tokens,output_tokens,cached_input_tokens,charge_micros,budget_micros,adjustment_micros,currency_code,cost_source,reconciliation_fingerprint,reconciles_entry_id,source,occurred_at_ms";
fn seeded(case:&str)->PathBuf {
 let root=Path::new(env!("CARGO_MANIFEST_DIR")).join("../../.runtime-qa/a3-legacy-search-ledger-tests").join(format!("{}-{}-{}-{}",case,std::process::id(),SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos(),SEQUENCE.fetch_add(1,Ordering::Relaxed)));
 std::fs::create_dir_all(&root).unwrap();drop(Ledger::open(&root).unwrap());
 let mut c=Connection::open(root.join("usage-ledger-v1.sqlite3")).unwrap();let tx=c.transaction().unwrap();
 let fixture:Value=serde_json::from_str(FIXTURE).unwrap();assert_eq!(fixture["schemaVersion"],3);
 let columns=COLUMNS.split(',').collect::<Vec<_>>();let placeholders=(1..=columns.len()).map(|i|format!("?{i}")).collect::<Vec<_>>().join(",");
 for row in fixture["rows"].as_array().unwrap() {
  let values=columns.iter().map(|name|match &row[*name]{Value::Null=>SqlValue::Null,Value::Number(n)=>SqlValue::Integer(n.as_i64().unwrap()),Value::String(s)=>SqlValue::Text(s.clone()),_=>panic!("Unexpected synthetic field")}).collect::<Vec<_>>();
  tx.execute(&format!("INSERT INTO usage_ledger_entries({COLUMNS}) VALUES({placeholders})"),params_from_iter(values)).unwrap();
  tx.execute("INSERT INTO usage_ledger_call_metadata(entry_id,metadata_json) VALUES(?1,?2)",rusqlite::params![row["entry_id"].as_str().unwrap(),serde_json::to_string(&row["callMetadata"]).unwrap()]).unwrap();
 }
 tx.commit().unwrap();root
}
fn snapshot(root:&Path)->Vec<(String,String)> {
 let c=Connection::open_with_flags(root.join("usage-ledger-v1.sqlite3"),rusqlite::OpenFlags::SQLITE_OPEN_READ_ONLY).unwrap();
 let version:i64=c.pragma_query_value(None,"user_version",|row|row.get(0)).unwrap();assert_eq!(version,3);
 let check:String=c.query_row("PRAGMA quick_check",[],|row|row.get(0)).unwrap();assert_eq!(check,"ok");
 let count:i64=c.query_row("SELECT COUNT(*) FROM usage_ledger_entries",[],|row|row.get(0)).unwrap();assert_eq!(count,4);
 let mut s=c.prepare("SELECT e.entry_id,m.metadata_json FROM usage_ledger_entries e JOIN usage_ledger_call_metadata m ON m.entry_id=e.entry_id ORDER BY e.entry_id").unwrap();let rows=s.query_map([],|row|Ok((row.get(0)?,row.get(1)?))).unwrap().collect::<Result<Vec<_>,_>>().unwrap();rows
}
#[test]
fn legacy_search_service_read_preserves_service_identity_without_inventing_llm_facts(){
 let root=seeded("identity");let ledger=Ledger::open(&root).unwrap();let rows=ledger.display_entries().unwrap();assert_eq!(rows.len(),3);
 assert_eq!(rows.iter().map(|row|row.entry_id.as_str()).collect::<Vec<_>>(),vec!["usage-legacy-luna-final","usage-legacy-search-b-pending","usage-legacy-search-a-final"]);
 for entry in rows.iter().filter(|row|row.entry_id.contains("legacy-search")) {
  let metadata=ledger.call_metadata(&entry.entry_id).unwrap().unwrap();assert_eq!(metadata.service_id.as_deref(),Some("ZHIPU_WEB_SEARCH"));assert_eq!(metadata.service_engine_id.as_deref(),Some("search_pro"));assert_eq!(metadata.model_display_name,"智谱网页搜索 · 高级版");
  assert_eq!(entry.requested_model_id,"");assert_eq!(entry.actual_model_id,None);assert_eq!((entry.input_tokens,entry.output_tokens,entry.cached_input_tokens,entry.charge_micros),(None,None,None,None));assert_eq!(entry.currency_code,None);assert_eq!(metadata.price_version,None);
 }
 assert_eq!(rows[1].kind,Kind::StreamPending);assert_eq!(rows[2].kind,Kind::FinalMeasured);assert_eq!((rows[0].input_tokens,rows[0].output_tokens,rows[0].charge_micros),(Some(5),Some(2),Some(4)));assert_eq!(rows[0].currency_code.as_deref(),Some("USD"));assert_eq!(ledger.all_entries().unwrap().len(),4,"settled pending stays immutable, only display is reconciled");
}
#[test]
fn legacy_search_service_cold_read_preserves_rows_metadata_and_schema(){
 let root=seeded("cold");let before=snapshot(&root);let entries_before=Ledger::open(&root).unwrap().all_entries().unwrap();
 for _ in 0..2 {let ledger=Ledger::open(&root).unwrap();let display=ledger.display_entries().unwrap();for entry in display {assert!(ledger.call_metadata(&entry.entry_id).unwrap().is_some());}assert_eq!(ledger.all_entries().unwrap(),entries_before);}
 assert_eq!(snapshot(&root),before);
}
#[test]
fn legacy_search_service_read_does_not_enable_new_service_or_recovery_writes(){
 let root=seeded("no-new-writer");let before=snapshot(&root);let ledger=Ledger::open(&root).unwrap();let mut entry=ledger.entry("usage-legacy-search-a-final").unwrap().unwrap();let metadata=ledger.call_metadata(&entry.entry_id).unwrap().unwrap();entry.entry_id="usage-new-service-rejected".into();entry.replay_token=entry.entry_id.clone();
 assert!(ledger.append_call(&entry,&metadata).unwrap_err().contains("dedicated receiver owner"));assert!(ledger.append_recoverable_call(&entry,&metadata).is_err());assert!(ledger.entry(&entry.entry_id).unwrap().is_none());
 // Even otherwise-valid model quantities cannot disguise an unowned service write.
 let mut disguised=ledger.entry("usage-legacy-luna-final").unwrap().unwrap();disguised.entry_id="usage-new-service-disguised-as-model".into();disguised.replay_token=disguised.entry_id.clone();
 assert!(ledger.append_call(&disguised,&metadata).unwrap_err().contains("dedicated receiver owner"));
 assert!(ledger.append_recoverable_call(&disguised,&metadata).unwrap_err().contains("restricted to measured retrieval calls"));
 assert!(ledger.entry(&disguised.entry_id).unwrap().is_none());drop(ledger);assert_eq!(snapshot(&root),before);
}
