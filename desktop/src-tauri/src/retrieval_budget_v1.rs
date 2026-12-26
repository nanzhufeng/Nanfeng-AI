//! Local application-side attachment search allowance. Provider receipts keep their currency.
use serde::{Deserialize, Serialize};

pub const MAX_GRANT: i64 = 9_000_000_000_000_000;

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Budget {
    pub granted: i64,
    pub spent: i64,
    pub peak: i64,
    pub currency: String,
    pub covered: usize,
    pub planned: usize,
    pub uncertain: bool,
    #[serde(default)]
    pub pause_reason: String,
}

impl Budget {
    pub fn add(&mut self, grant: i64) -> Result<(), String> {
        if !(0..=MAX_GRANT).contains(&self.granted)
            || !(0..=MAX_GRANT - self.granted).contains(&grant)
            || self.covered > self.planned
            || !(0..=self.spent).contains(&self.peak)
            || !matches!(self.currency.as_str(), "" | "USD" | "CNY")
            || self.currency.is_empty() && self.spent != 0
        {
            return Err("检索预算无效，已停止续查".into());
        }
        self.granted += grant;
        Ok(())
    }

    fn cny(&self, amount: i64) -> i64 {
        if self.currency != "USD" {
            return amount;
        }
        // Same application exchange rate and round-up at one micro-yuan as Android.
        const SCALE: i128 = 1_000_000_000_000_000_000;
        ((amount as i128 * 6_720_309_145_556_032_632 + SCALE - 1) / SCALE).min(i64::MAX as i128)
            as i64
    }

    pub fn minimum_extra(&self) -> i64 {
        if self.granted==0 {return 0;}
        self.cny(self.spent.saturating_add(self.peak.max(1)))
            .saturating_sub(self.granted)
            .max(0)
    }

    pub fn can_search(&self) -> bool {
        !self.uncertain && self.spent.checked_add(self.peak).is_some_and(|next|
            self.granted==0 || self.cny(self.spent)<self.granted && self.cny(next)<=self.granted)
    }

    pub fn record(&mut self, currency: Option<&str>, cost: Option<i64>) {
        let valid = currency.filter(|c| {
            matches!(*c, "USD" | "CNY") && (self.currency.is_empty() || self.currency == *c)
        });
        if let (Some(code), Some(amount)) = (
            valid,
            cost.filter(|v| (0..=i64::MAX - self.spent).contains(v)),
        ) {
            self.currency = code.to_owned();
            self.spent += amount;
            self.peak = self.peak.max(amount);
        } else {
            self.uncertain = true;
        }
    }

    pub fn summary(&self) -> String {
        let money = |v: i64| {
            format!("¥{}.{:06}", v / 1_000_000, v % 1_000_000)
                .trim_end_matches('0')
                .trim_end_matches('.')
                .to_owned()
        };
        if self.granted==0 {
            let used=if self.uncertain && self.currency.is_empty() {"未知".into()}
                else {money(self.cny(self.spent))+if self.uncertain {" + 未知"} else {""}};
            return format!("未设检索预算 · 已用 {used}");
        }
        if self.uncertain && self.currency.is_empty() {
            return format!("检索预算 {} · 已用 未知 · 剩余待确认", money(self.granted));
        }
        let used = self.cny(self.spent);
        let balance = if self.uncertain {
            " + 未知 · 剩余待确认".to_owned()
        } else if used > self.granted {
            format!(" · 超出 {} · 剩余 ¥0", money(used - self.granted))
        } else {
            format!(" · 剩余 {}", money(self.granted - used))
        };
        format!(
            "检索预算 {} · 已用 {}{balance}",
            money(self.granted),
            money(used)
        )
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reserve_requires_known_consistent_receipts_and_explicit_grants() {
        let mut b = Budget::default();
        assert!(b.can_search());
        assert!(b.add(-1).is_err());
        assert!(b.add(MAX_GRANT + 1).is_err());
        b.add(1_000_000).unwrap();
        let mut unknown = b.clone();
        unknown.record(None, None);
        assert!(!unknown.can_search());
        assert_eq!(unknown.summary(), "检索预算 ¥1 · 已用 未知 · 剩余待确认");
        b.record(Some("CNY"), Some(500_000));
        assert!(b.can_search());
        let mut changed = b.clone();
        changed.record(Some("USD"), Some(1));
        assert!(!changed.can_search());
        b.record(Some("CNY"), Some(1));
        assert!(!b.can_search());
        assert_eq!(b.minimum_extra(), 1);
        b.record(Some("CNY"), Some(i64::MAX));
        assert!(!b.can_search());
    }
}
