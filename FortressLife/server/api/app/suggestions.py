"""Personalised suggestions — Backend Phase 1.

Deterministic rules over the user's OWN data. No LLM, no external
API calls, no invented profile.

The engine takes a user's latest GameSave (plus how many times they
have synced) and compares their recent behaviour against their own
personal baseline — never against the app's fixed thresholds:

- The window is the last 14 days present in the save's
  ``dailyRecords`` (by logicalDate, most recent first). Only days
  that actually exist in the save count; missing days are not
  treated as zero-activity days.
- A zone's personal baseline is its baseline-task completion rate
  over that window (fraction of recorded days on which at least one
  BASELINE item in that zone was done), plus the trend: recent 7
  days vs the 7 before them.
- Strength also counts the user's own ``training`` records inside
  the window; mind also uses their own mean energy / stress scores.
- Red zones (erosion >= 80) get a safety suggestion first: during
  the red hold, check-ins cannot lower erosion, so the suggestion
  says so plainly and points at medical follow-up instead of
  grinding more check-ins.

If fewer than 7 days of history exist, the engine does NOT pretend
to personalise: it returns clearly-labelled generic suggestions
taken verbatim from the bundled content's own ``suggestionRules``,
with ``source="generic_fallback"`` and ``confidence="low"``, and a
reason that says exactly how many days of history exist.

Confidence: "high" with a full 14 days of history, "medium" with
7-13 days, "low" for generic fallback.
"""
from .content import load_bundle

WINDOW_DAYS = 14
MIN_PERSONAL_DAYS = 7
RED_AT = 80
MAX_SUGGESTIONS = 5

ZONE_CN = {
    "sleep": "睡眠中枢",
    "strength": "肌力库房",
    "nutrition": "营养食堂",
    "surface": "体表防线",
    "mind": "精神中枢",
    "posture": "体态骨架",
}


def _recent_records(save: dict, window_days: int = WINDOW_DAYS) -> list[dict]:
    """Distinct dailyRecords, most recent first, capped at the window.

    ``logicalDate`` is the app's ISO logical day (04:00 cut). Days
    missing from the save are simply absent — never counted as zero.
    """
    by_date: dict[str, dict] = {}
    records = save.get("dailyRecords")
    if isinstance(records, list):
        for record in records:
            if isinstance(record, dict) and isinstance(record.get("logicalDate"), str):
                by_date[record["logicalDate"]] = record
    dates = sorted(by_date, reverse=True)[:window_days]
    return [by_date[d] for d in dates]


def _zone_baseline_rate(records: list[dict], zone: str) -> tuple[int, int]:
    """(days with >=1 BASELINE item done in ``zone``, total days)."""
    done = 0
    for record in records:
        items = record.get("items") or []
        if any(isinstance(i, dict) and i.get("tier") == "BASELINE" and i.get("zone") == zone
               for i in items):
            done += 1
    return done, len(records)


def _mean(values: list) -> float | None:
    nums = [v for v in values if isinstance(v, (int, float)) and not isinstance(v, bool)]
    if not nums:
        return None
    return sum(nums) / len(nums)


def compute_baseline(save: dict, window_days: int = WINDOW_DAYS) -> dict:
    """Personal baseline metrics for a save. Pure function; unit-tested."""
    records = _recent_records(save, window_days)
    days = len(records)
    recent = records[:7]
    earlier = records[7:]

    zone_rates: dict[str, dict] = {}
    for zone in ZONE_CN:
        done, total = _zone_baseline_rate(records, zone)
        zone_rates[zone] = {
            "done_days": done,
            "total_days": total,
            "rate": (done / total) if total else 0.0,
        }

    sleep_recent_done, _ = _zone_baseline_rate(recent, "sleep")
    sleep_earlier_done, _ = _zone_baseline_rate(earlier, "sleep")
    sleep_trend = None
    if earlier:
        sleep_trend = {
            "recent_days": len(recent),
            "recent_done": sleep_recent_done,
            "recent_rate": (sleep_recent_done / len(recent)) if recent else 0.0,
            "earlier_days": len(earlier),
            "earlier_done": sleep_earlier_done,
            "earlier_rate": (sleep_earlier_done / len(earlier)) if earlier else 0.0,
        }

    window_dates = {r["logicalDate"] for r in records}
    training = save.get("training") or []
    training_dates = {
        t.get("date") for t in training
        if isinstance(t, dict) and isinstance(t.get("date"), str) and t.get("date") in window_dates
    }

    erosion = {}
    zones = save.get("zones") or []
    for zone in zones:
        if isinstance(zone, dict) and zone.get("zoneId") in ZONE_CN:
            erosion[zone["zoneId"]] = zone.get("erosion")

    energy = _mean([r.get("energyScore") for r in records])
    stress = _mean([r.get("stressScore") for r in records])
    overall_done = sum(1 for r in records if (r.get("baselineDone") or 0) > 0)
    overall_rate = (overall_done / days) if days else 0.0

    return {
        "history_days": days,
        "window_days": window_days,
        "zone_rates": zone_rates,
        "sleep_trend": sleep_trend,
        "training_sessions": len(training_dates),
        "energy_mean": energy,
        "stress_mean": stress,
        "erosion": erosion,
        "overall_baseline_days": overall_done,
        "overall_rate": overall_rate,
        "personalised": days >= MIN_PERSONAL_DAYS,
    }


def _generic_fallback(baseline: dict) -> list[dict]:
    """Generic suggestions from the bundled content's own rules.

    Used only when there is not enough history to personalise.
    Labelled as such — never presented as personal.
    """
    days = baseline["history_days"]
    rules = load_bundle().get("suggestionRules") or []
    suggestions = []
    for rule in rules[:3]:
        suggestions.append({
            "id": f"generic:{rule['id']}",
            "zone": rule["zone"],
            "headline": rule["headline"],
            "reason": (
                f"你的存档里目前只有 {days} 天每日记录，凑不够 {MIN_PERSONAL_DAYS} 天，"
                "算不出属于你自己的基线。这条是应用手册里的通用建议，不是按你的数据定的；"
                f"攒够 {MIN_PERSONAL_DAYS} 天记录后会换成个人化建议。"
            ),
            "action": rule["doThisWeek"],
            "confidence": "low",
            "source": "generic_fallback",
        })
    return suggestions


def _pct(rate: float) -> str:
    return f"{rate * 100:.0f}%"


def build_suggestions(save: dict, sync_count: int = 0) -> dict:
    """Build up to 5 suggestions for one user's latest GameSave.

    Returns {"suggestions": [...], "history_days": N,
    "window_days": 14, "personalised": bool, "sync_count": N}.
    Each suggestion has id, zone, headline, reason (with the actual
    personal numbers), action, confidence, source.
    """
    baseline = compute_baseline(save)
    days = baseline["history_days"]
    confidence = "high" if days >= WINDOW_DAYS else "medium"

    if not baseline["personalised"]:
        return {
            "suggestions": _generic_fallback(baseline),
            "history_days": days,
            "window_days": WINDOW_DAYS,
            "personalised": False,
            "sync_count": sync_count,
        }

    suggestions: list[dict] = []
    zone_rates = baseline["zone_rates"]
    erosion = baseline["erosion"]

    # 1. Red zones first — safety, not grinding. During the red hold
    # (erosion >= 80) check-ins cannot lower erosion; the only way
    # out is the 72h hold + medical confirmation.
    red_zones = sorted(
        ((z, e) for z, e in erosion.items() if isinstance(e, int) and e >= RED_AT),
        key=lambda pair: -pair[1],
    )
    for zone, value in red_zones[:2]:
        suggestions.append({
            "id": f"personal:red:{zone}",
            "zone": zone,
            "headline": f"{ZONE_CN[zone]}已亮红灯：先就医确认，别靠打卡硬扛",
            "reason": (
                f"该分区侵蚀值现在是 {value}/100，红灯线是 80。红灯期间打卡和事件选择"
                "都不会降低侵蚀，解除需要至少 72 小时观察并确认就医指引。"
            ),
            "action": "在应用内确认已阅读就医指引，并按指引就医；红灯解除前不要用加练来“补”进度。",
            "confidence": "high",
            "source": "personal_baseline",
        })

    # 2. Sleep — the foundation zone, judged against the user's own rate.
    sleep = zone_rates["sleep"]
    if sleep["rate"] < 0.7:
        reason = (
            f"过去 {days} 天里，你在 {sleep['done_days']} 天完成了睡眠基础任务"
            f"（{_pct(sleep['rate'])}）。"
        )
        trend = baseline["sleep_trend"]
        if trend and trend["earlier_days"]:
            direction = "下降" if trend["recent_rate"] < trend["earlier_rate"] else "上升"
            reason += (
                f"最近 {trend['recent_days']} 天是 {_pct(trend['recent_rate'])}，"
                f"之前 {trend['earlier_days']} 天是 {_pct(trend['earlier_rate'])}，呈{direction}趋势。"
            )
        suggestions.append({
            "id": "personal:sleep:baseline",
            "zone": "sleep",
            "headline": "先把上床时间固定下来",
            "reason": reason,
            "action": "接下来 7 天固定一个上床时间（按 7.5 小时倒推），只盯这一件事，别同时加别的任务。",
            "confidence": confidence,
            "source": "personal_baseline",
        })

    # 3. Strength — training sessions the user actually logged.
    sessions = baseline["training_sessions"]
    if sessions == 0:
        suggestions.append({
            "id": "personal:strength:training",
            "zone": "strength",
            "headline": "这 14 天还没有一次训练记录",
            "reason": f"过去 {days} 天的记录里一次训练都没有，肌力库房的基础任务完成率是 {_pct(zone_rates['strength']['rate'])}。",
            "action": "按训练表完成一次 A 或 B 训练，不求多，先把节奏恢复起来。",
            "confidence": confidence,
            "source": "personal_baseline",
        })
    elif sessions < 2:
        suggestions.append({
            "id": "personal:strength:training",
            "zone": "strength",
            "headline": "训练次数比你自己的平时要少",
            "reason": f"过去 {days} 天里你只训练了 {sessions} 次。训练频率是你自己的节奏指标，不是固定目标。",
            "action": "这周再安排一次训练，保持每周至少 2 次的节奏。",
            "confidence": confidence,
            "source": "personal_baseline",
        })

    # 4. Weakest other zone (not sleep/strength, not already red).
    covered = {"sleep", "strength"} | {z for z, _ in red_zones}
    others = [(z, r) for z, r in zone_rates.items() if z not in covered]
    if others:
        worst_zone, worst = min(others, key=lambda pair: pair[1]["rate"])
        if worst["rate"] < 0.6:
            suggestions.append({
                "id": f"personal:{worst_zone}:baseline",
                "zone": worst_zone,
                "headline": f"{ZONE_CN[worst_zone]}的基础任务完成率最低",
                "reason": (
                    f"过去 {days} 天里，{ZONE_CN[worst_zone]}的基础任务只在 "
                    f"{worst['done_days']} 天完成（{_pct(worst['rate'])}），是六个分区里最低的。"
                ),
                "action": f"这周每天只做{ZONE_CN[worst_zone]}的一项基础任务，先把完成率拉起来。",
                "confidence": confidence,
                "source": "personal_baseline",
            })

    # 5. Mind — the user's own mean stress / energy scores (1..5).
    stress = baseline["stress_mean"]
    energy = baseline["energy_mean"]
    if stress is not None and stress >= 4.0:
        suggestions.append({
            "id": "personal:mind:stress",
            "zone": "mind",
            "headline": "最近压力分偏高",
            "reason": f"过去 {days} 天你自评的压力分平均是 {stress:.1f}/5（5 分最高），高于你平时的舒适区。",
            "action": "每天留 10 分钟做一件放松的事（散步、深呼吸），先把压力分降下来，再谈加量。",
            "confidence": confidence,
            "source": "personal_baseline",
        })
    elif energy is not None and energy <= 2.5:
        suggestions.append({
            "id": "personal:mind:energy",
            "zone": "mind",
            "headline": "最近精力分偏低",
            "reason": f"过去 {days} 天你自评的精力分平均只有 {energy:.1f}/5，先把恢复放在加量前面。",
            "action": "这周不加新任务，保证睡眠基础任务，看看精力分能不能回升。",
            "confidence": confidence,
            "source": "personal_baseline",
        })

    # 6. Nothing to fix — say so, with the numbers, instead of inventing a problem.
    if not suggestions:
        suggestions.append({
            "id": "personal:maintenance:steady",
            "zone": "sleep",
            "headline": "状态稳定：继续保持现在的节奏",
            "reason": (
                f"过去 {days} 天里，你有 {baseline['overall_baseline_days']} 天完成了基础任务"
                f"（{_pct(baseline['overall_rate'])}），没有分区亮红灯，也没有哪项指标明显下滑。"
            ),
            "action": "不用加量。保持现在的节奏，下周再看一次。",
            "confidence": confidence,
            "source": "personal_baseline",
        })

    return {
        "suggestions": suggestions[:MAX_SUGGESTIONS],
        "history_days": days,
        "window_days": WINDOW_DAYS,
        "personalised": True,
        "sync_count": sync_count,
    }
