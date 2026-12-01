#!/usr/bin/env python3
"""Build the FortressLife content v2 bundle — Backend Phase 3.

Takes the bundled v1 file verbatim (api/content/content.json) and
APPENDS new items only; no v1 item is changed or removed. The output
(api/content/content_v2.json) is validated with the Phase 1 validator
(app/content_validation.py) before it is written.

v2 additions (changelog: "v2: +6 scenario events, +4 advanced tasks,
+6 knowledge entries"):
- 6 scenario events, one per zone, 3 options each, deltas in the same
  ranges as v1 (-2..-1 for the kind choice, +1..+4 for the costly
  one), minGapDays 3-10 like v1.
- 4 ADVANCED tasks, one each for the four zones that have only one
  advanced task in v1 (nutrition, surface, posture, mind). strength
  and sleep already have two each and get none.
- 6 knowledge entries: 2 MYTH, 2 REDLINE, 2 MEDICAL, in v1 style
  (tab/id/title/anchor/body, body with blank-line paragraphs).

Usage: python scripts/build_content_v2.py   (run from api/)
"""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from app.content_validation import bundle_counts, validate_content_bundle  # noqa: E402

V1_PATH = Path(__file__).resolve().parent.parent / "content" / "content.json"
V2_PATH = Path(__file__).resolve().parent.parent / "content" / "content_v2.json"

CHANGELOG = "v2: +6 scenario events (one per zone), +4 advanced tasks (nutrition/surface/posture/mind), +6 knowledge entries (2 MYTH, 2 REDLINE, 2 MEDICAL); no v1 item changed or removed"

NEW_EVENTS = [
    {
        "id": "event.sleepless_night", "title": "失眠的夜里", "zone": "sleep",
        "illustration": "event_sleepless_night", "searchKeyword": "深夜 失眠 卧室 手绘插画",
        "tags": ["night"],
        "description": "躺下四十分钟了，一点困意都没有。脑子里全是白天没做完的事。",
        "manualHint": "手册：越是「努力入睡」越难睡着。起来做点单调的事，比在床上翻身更有效。",
        "minGapDays": 5,
        "options": [
            {"id": "get_up", "label": "起来读几页纸质书，等困了再睡",
             "resultText": "你读了十页，眼睛开始发沉。回去躺下，很快睡着了。",
             "deltas": {"sleep": -2, "mind": -1}, "manualAnchor": "sleep.hygiene.lights_out"},
            {"id": "stay", "label": "继续躺着数羊",
             "resultText": "数到两百多只，你还是醒着。半夜两点，你看了眼表。",
             "deltas": {"sleep": 1, "mind": 1}, "manualAnchor": "sleep.duration.seven_half"},
            {"id": "phone", "label": "拿起手机刷到困",
             "resultText": "刷到三点，眼睛发干，明天七点的闹钟像个笑话。",
             "deltas": {"sleep": 4, "surface": 1}, "manualAnchor": "sleep.debt.not_free"},
        ],
    },
    {
        "id": "event.gym_crowded", "title": "健身房器械被占了", "zone": "strength",
        "illustration": "event_gym_crowded", "searchKeyword": "健身房 器械 排队 手绘插画",
        "tags": ["training"],
        "description": "深蹲架前排了两个人，看样子还要等二十分钟。你今天的训练时间只剩半小时。",
        "manualHint": "手册：动作标准优先于重量，也优先于器械。用自重动作替代，效果不会差太多。",
        "minGapDays": 4,
        "options": [
            {"id": "bodyweight", "label": "改做自重：深蹲、俯卧撑、划船",
             "resultText": "你换了一套动作，练完照样出汗。时间刚刚好。",
             "deltas": {"strength": -2}, "manualAnchor": "strength.program.session_a"},
            {"id": "wait", "label": "等着，刷会儿手机",
             "resultText": "等了十五分钟，你练了两组就得走了。",
             "deltas": {"strength": 1}, "manualAnchor": "strength.minimum.movement"},
            {"id": "skip", "label": "算了，今天不练了",
             "resultText": "你回家瘫在沙发上。明天这组训练还得补。",
             "deltas": {"strength": 3, "mind": 1}, "manualAnchor": "strength.minimum.movement"},
        ],
    },
    {
        "id": "event.milk_tea", "title": "奶茶第二杯半价", "zone": "nutrition",
        "illustration": "event_milk_tea", "searchKeyword": "奶茶 优惠 手绘插画",
        "tags": ["social"],
        "description": "路过奶茶店，第二杯半价。同事问你要不要拼一单，你今天已经喝过一杯了。",
        "manualHint": "手册：一杯奶茶的糖顶一顿饭的量。偶尔喝没事，连着喝就是模式。",
        "minGapDays": 4,
        "options": [
            {"id": "skip", "label": "不喝了，回去喝水",
             "resultText": "你走了。同事也没说什么。",
             "deltas": {"nutrition": -1}, "manualAnchor": "nutrition.social.rule"},
            {"id": "share", "label": "拼一单，两人分一杯",
             "resultText": "你们分了一杯，甜是甜了，但量减半了。",
             "deltas": {"nutrition": 1}, "manualAnchor": "nutrition.social.rule"},
            {"id": "two", "label": "两杯都拿下，快乐加倍",
             "resultText": "两杯下肚，晚上胃有点胀，睡前还在反酸。",
             "deltas": {"nutrition": 3, "sleep": 1}, "manualAnchor": "nutrition.alcohol.cost"},
        ],
    },
    {
        "id": "event.no_shade", "title": "太阳很大，没带伞", "zone": "surface",
        "illustration": "event_no_shade", "searchKeyword": "烈日 防晒 夏天 手绘插画",
        "tags": [],
        "description": "中午出门办事，太阳晒得人发烫。你没涂防晒，也没带伞，路上要走二十分钟。",
        "manualHint": "手册：防晒不是为了变白，是为了少晒伤。阴天和室内靠窗也一样有紫外线。",
        "minGapDays": 5,
        "options": [
            {"id": "buy", "label": "进便利店买一支防晒，现涂现用",
             "resultText": "你涂了一元硬币的量。回来脸上没晒红。",
             "deltas": {"surface": -2}, "manualAnchor": "surface.daily.cleanse_sunscreen"},
            {"id": "shade", "label": "走阴凉处，躲着太阳走",
             "resultText": "你绕了点路，晒到的地方还是有点发烫。",
             "deltas": {"surface": 1}, "manualAnchor": "surface.sunscreen.retouch"},
            {"id": "ignore", "label": "就二十分钟，晒晒算了",
             "resultText": "回来脖子后面红了一片，晚上洗澡有点刺痛。",
             "deltas": {"surface": 3}, "manualAnchor": "surface.daily.cleanse_sunscreen"},
        ],
    },
    {
        "id": "event.group_chat", "title": "群消息 99+ 未读", "zone": "mind",
        "illustration": "event_group_chat", "searchKeyword": "手机 群聊 消息 手绘插画",
        "tags": ["work"],
        "description": "三个工作群加起来 99+ 未读。你点开怕被淹没，不点开又怕错过重要的事。",
        "manualHint": "手册：信息焦虑的解法不是「全看完」，是给自己一个固定的处理时间。",
        "minGapDays": 3,
        "options": [
            {"id": "batch", "label": "设个免打扰，晚上八点集中看一次",
             "resultText": "你把群折叠了。八点一看，其实只有两条跟你有关。",
             "deltas": {"mind": -2}, "manualAnchor": "mind.daily.offline_break"},
            {"id": "skim", "label": "快速翻一遍，只回提到你的",
             "resultText": "你翻了十分钟，回了两条。还行，没陷进去。",
             "deltas": {"mind": 1}, "manualAnchor": "mind.stress.triage"},
            {"id": "drown", "label": "从头到尾全看完",
             "resultText": "你看了四十分钟，什么也没记住，还更焦虑了。",
             "deltas": {"mind": 3, "sleep": 1}, "manualAnchor": "mind.daily.offline_break"},
        ],
    },
    {
        "id": "event.long_train", "title": "五小时的高铁", "zone": "posture",
        "illustration": "event_long_train", "searchKeyword": "高铁 座位 长途 手绘插画",
        "tags": [],
        "description": "高铁要坐五个小时，靠窗的座位。你已经坐了一个小时，腰开始有点僵。",
        "manualHint": "手册：久坐的伤害来自「不动」，不是坐姿不够标准。每小时起身比买人体工学椅更有效。",
        "minGapDays": 6,
        "options": [
            {"id": "stand_hourly", "label": "每小时起来，在车厢连接处站两分钟",
             "resultText": "你每站起来一次，腰就松一点。到站时还能直着腰下车。",
             "deltas": {"posture": -2, "mind": -1}, "manualAnchor": "posture.daily.break_sitting"},
            {"id": "stretch_seat", "label": "在座位上拉一下脖子和肩",
             "resultText": "你拉了几下，缓解有限，但比不动强。",
             "deltas": {"posture": -1}, "manualAnchor": "posture.stretch.routine"},
            {"id": "sit_through", "label": "一口气坐到底",
             "resultText": "到站你站起来，腰像生了锈，走路都得扶着。",
             "deltas": {"posture": 3}, "manualAnchor": "posture.sitting.cost"},
        ],
    },
]

NEW_TASKS = [
    {"id": "advanced.nutrition.protein_breakfast", "tier": "ADVANCED", "zone": "nutrition",
     "title": "早餐吃够蛋白质", "hint": "鸡蛋、牛奶、豆浆，至少一种，吃够一个拳头量。",
     "manualAnchor": "nutrition.protein.per_meal", "erosionMilli": -2000, "stones": 5},
    {"id": "advanced.surface.moisturize", "tier": "ADVANCED", "zone": "surface",
     "title": "睡前保湿一次", "hint": "洗完脸三分钟内涂保湿，别等脸干了再想起来。",
     "manualAnchor": "surface.daily.cleanse_sunscreen", "erosionMilli": -2000, "stones": 5},
    {"id": "advanced.posture.desk_setup", "tier": "ADVANCED", "zone": "posture",
     "title": "把屏幕垫到视线高度", "hint": "书、支架都行，屏幕上沿和眼睛平齐，脖子不用低头。",
     "manualAnchor": "posture.daily.break_sitting", "erosionMilli": -2000, "stones": 5},
    {"id": "advanced.mind.journal", "tier": "ADVANCED", "zone": "mind",
     "title": "睡前写三行今日记录", "hint": "今天做了什么、什么感觉、明天想做什么，各写一行就够。",
     "manualAnchor": "mind.daily.offline_break", "erosionMilli": -2000, "stones": 5},
]

NEW_KNOWLEDGE = [
    {"tab": "MYTH", "id": "myth.protein_kidney", "title": "吃蛋白粉会伤肾？",
     "anchor": "myth.protein.kidney",
     "body": "对肾功能正常的人，目前没有证据表明适量摄入蛋白质或乳清蛋白粉会损伤肾脏。\n\n肾脏真正怕的是：长期高血压、糖尿病控制不佳、乱吃止痛药和来路不明的补剂。\n\n如果你已经有肾病，蛋白质摄入量需要医生根据指标来定，不能自己按健身食谱吃。"},
    {"tab": "MYTH", "id": "myth.sunscreen_indoors", "title": "阴天、室内不用防晒？",
     "anchor": "myth.sunscreen.indoors",
     "body": "云层只能挡住一部分紫外线，阴天的紫外线强度常常仍有晴天的六七成。\n\n靠窗坐着、开车时，玻璃能挡 UVB，但大部分 UVA 还是会穿透。\n\n防晒不是晴天的专利，是白天的习惯。出门前涂，比晒红了再补强得多。"},
    {"tab": "REDLINE", "id": "redline.alcohol_sleep", "title": "红线：用酒精助眠",
     "anchor": "redline.alcohol.sleep",
     "body": "睡前喝酒确实会让你更快入睡，但它会打碎后半夜的睡眠结构：深睡减少、容易早醒、多梦。\n\n出现以下情况，停下来而不是加量：\n\n· 不喝就睡不着，越喝越多\n· 早上起来头痛、口干，比没喝还累\n· 白天靠咖啡提神，晚上靠酒入睡\n\n酒精不是安眠药。长期用它助眠，是在用第二天的状态换今晚的困意。"},
    {"tab": "REDLINE", "id": "redline.painkiller_train", "title": "红线：吃止痛药继续训练",
     "anchor": "redline.painkiller.train",
     "body": "止痛药掩盖的是信号，不是伤本身。\n\n吃着止痛药练下去，可能出现的情况：\n\n· 本该休息的关节继续受力，伤上加伤\n· 疼痛被压住，动作代偿，伤到别的地方\n· 练完药效一过，疼痛加倍回来\n\n训练前吃止痛药「预防疼痛」，是健身房里最危险的习惯之一。"},
    {"tab": "MEDICAL", "id": "medical.sleep_apnea", "title": "医疗：打鼾憋醒要去看医生",
     "anchor": "medical.sleep.apnea",
     "body": "如果你长期出现以下情况，建议去呼吸科或睡眠中心评估：\n\n· 打鼾声大，伴随呼吸暂停、憋醒\n· 白天怎么睡都困，开车会打盹\n· 早上起来口干、头痛\n\n这可能是睡眠呼吸暂停综合征。它不只是「睡得不好」，长期会增加高血压、心律失常的风险。\n\n别自己买止鼾器硬扛，先确诊，再决定怎么治。"},
    {"tab": "MEDICAL", "id": "medical.back_pain_redflag", "title": "医疗：腰痛出现这些信号要立刻就医",
     "anchor": "medical.back.pain",
     "body": "大多数腰痛是肌肉性的，休息几天会好。但出现以下任一情况，不要等：\n\n· 腿麻、无力，走路发软\n· 大小便异常、会阴区麻木\n· 发烧、体重不明原因下降\n· 外伤后出现的腰痛\n· 疼痛持续超过六周没有缓解\n\n这些是需要尽快评估的信号，拖着只会让问题变复杂。"},
]


def build() -> dict:
    v1 = json.loads(V1_PATH.read_text(encoding="utf-8"))
    v2 = dict(v1)
    v2["version"] = 2
    v2["tasks"] = list(v1["tasks"]) + NEW_TASKS
    v2["events"] = list(v1["events"]) + NEW_EVENTS
    v2["knowledge"] = list(v1["knowledge"]) + NEW_KNOWLEDGE
    # Prove no v1 item was touched: every v1 entry must appear verbatim.
    for key in ("tasks", "events", "knowledge", "levels", "achievements", "exercises", "suggestionRules"):
        assert v2[key][: len(v1[key])] == v1[key], f"v1 {key} was modified"
    errors = validate_content_bundle(v2)
    if errors:
        raise SystemExit(f"v2 bundle failed validation:\n" + "\n".join(errors))
    return v2


def main() -> None:
    v2 = build()
    V2_PATH.write_text(json.dumps(v2, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print(f"wrote {V2_PATH}  counts={bundle_counts(v2)}")
    print(f"changelog: {CHANGELOG}")


if __name__ == "__main__":
    main()
