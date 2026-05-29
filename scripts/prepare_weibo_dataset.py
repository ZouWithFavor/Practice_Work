import argparse
import csv
import json
import os
import random
from collections import defaultdict
from datetime import datetime, timedelta, timezone


TARGET_SPLITS = {
    "train": {"rumour": 1449, "non-rumour": 2768},
    "dev": {"rumour": 168, "non-rumour": 345},
    "test": {"rumour": 185, "non-rumour": 349},
}
LABEL_MAPPING = {
    "谣言": "rumour",
    "事实": "non-rumour",
}
TIME_FORMATS = (
    "%a %b %d %H:%M:%S %z %Y",
    "%Y/%m/%d %H:%M:%S",
    "%Y-%m-%d %H:%M:%S",
    "%Y/%m/%d",
    "%Y-%m-%d",
)
TWITTER_TIME_FORMAT = "%a %b %d %H:%M:%S %z %Y"


def parse_args():
    parser = argparse.ArgumentParser(description="Convert the Weibo dataset into GCAN fixed-split JSONL files.")
    parser.add_argument("--weibo-dir", default="project-data/weibo", help="Directory containing news.csv/social_context.csv/user.csv")
    parser.add_argument("--output-dir", default="project-data/weibo/processed", help="Output directory for processed JSONL splits")
    parser.add_argument("--seed", type=int, default=42, help="Deterministic sampling seed")
    parser.add_argument("--min-nodes", type=int, default=3, help="Minimum nodes per event after adding the synthetic root")
    return parser.parse_args()


def parse_time(value):
    raw_value = (value or "").strip()
    if not raw_value:
        return None
    for fmt in TIME_FORMATS:
        try:
            parsed = datetime.strptime(raw_value, fmt)
            return parsed.replace(tzinfo=timezone.utc)
        except ValueError:
            continue
    return None


def format_twitter_time(dt):
    return dt.astimezone(timezone.utc).strftime(TWITTER_TIME_FORMAT)


def build_source_text(row):
    title = (row.get("title") or "").strip()
    content = (row.get("content") or "").strip()
    if title and content:
        return f"{title}\n{content}"
    return title or content


def normalize_bool(value):
    return str(value or "").strip().lower() == "verified"


def to_int(value):
    try:
        return int(float(value or 0))
    except (TypeError, ValueError):
        return 0


def default_user(screen_name="", display_name="", created_at=""):
    return {
        "screen_name": screen_name,
        "name": display_name or screen_name,
        "description": "",
        "followers_count": 0,
        "friends_count": 0,
        "statuses_count": 0,
        "verified": False,
        "geo_enabled": False,
        "created_at": created_at,
    }


def build_user_map(user_csv_path):
    user_map = {}
    with open(user_csv_path, "r", encoding="utf-8-sig", newline="") as file:
        reader = csv.DictReader(file)
        for row in reader:
            name = (row.get("name") or "").strip()
            if not name or name in user_map:
                continue
            created_at = parse_time(row.get("create_time"))
            user_map[name] = {
                "screen_name": name,
                "name": name,
                "description": (row.get("description") or "").strip(),
                "followers_count": to_int(row.get("follower_count")),
                "friends_count": to_int(row.get("following_count")),
                "statuses_count": to_int(row.get("post_count")),
                "verified": normalize_bool(row.get("have_verification")),
                "geo_enabled": False,
                "created_at": "" if created_at is None else format_twitter_time(created_at),
            }
    return user_map


def load_eligible_news(news_csv_path):
    news_rows = {}
    label_totals = defaultdict(int)
    with open(news_csv_path, "r", encoding="utf-8-sig", newline="") as file:
        reader = csv.DictReader(file)
        for row in reader:
            label = LABEL_MAPPING.get((row.get("label") or "").strip())
            if label is None:
                continue
            source_text = build_source_text(row)
            if not source_text:
                continue
            news_id = (row.get("news_id") or "").strip()
            if not news_id:
                continue
            news_rows[news_id] = row
            label_totals[label] += 1
    return news_rows, dict(label_totals)


def count_contexts(context_csv_path, eligible_news_ids):
    counts = defaultdict(int)
    with open(context_csv_path, "r", encoding="utf-8-sig", newline="") as file:
        reader = csv.DictReader(file)
        for row in reader:
            news_id = (row.get("news_id") or "").strip()
            if news_id in eligible_news_ids:
                counts[news_id] += 1
    return counts


def total_target_count(label):
    return sum(split_counts[label] for split_counts in TARGET_SPLITS.values())


def choose_news_ids(news_rows, context_counts, min_nodes, seed):
    candidates_by_label = defaultdict(list)
    eligible_count = 0
    for news_id, row in news_rows.items():
        label = LABEL_MAPPING[(row.get("label") or "").strip()]
        node_count = context_counts.get(news_id, 0) + 1
        if node_count < min_nodes:
            continue
        eligible_count += 1
        candidates_by_label[label].append((node_count, news_id))

    selected_by_label = {}
    split_assignments = {}
    manifest = {
        "raw_binary_news_count": len(news_rows),
        "eligible_min_nodes_count": eligible_count,
        "eligible_label_distribution": {
            label: len(items) for label, items in candidates_by_label.items()
        },
        "targets": TARGET_SPLITS,
    }

    for label, candidates in candidates_by_label.items():
        candidates.sort(key=lambda item: (-item[0], item[1]))
        target_count = total_target_count(label)
        if len(candidates) < target_count:
            raise RuntimeError(f"Not enough eligible {label} events: need {target_count}, got {len(candidates)}")
        selected = [news_id for _, news_id in candidates[:target_count]]
        random.Random(f"{seed}:{label}").shuffle(selected)
        selected_by_label[label] = selected

    for split_name, split_target in TARGET_SPLITS.items():
        split_assignments[split_name] = []
        for label in ("rumour", "non-rumour"):
            take_count = split_target[label]
            selected = selected_by_label[label][:take_count]
            selected_by_label[label] = selected_by_label[label][take_count:]
            split_assignments[split_name].extend(selected)

    manifest["selected_label_distribution"] = {
        split_name: {
            "rumour": sum(1 for news_id in split_assignments[split_name] if LABEL_MAPPING[news_rows[news_id]["label"]] == "rumour"),
            "non-rumour": sum(1 for news_id in split_assignments[split_name] if LABEL_MAPPING[news_rows[news_id]["label"]] == "non-rumour"),
        }
        for split_name in split_assignments
    }
    return split_assignments, manifest


def load_selected_contexts(context_csv_path, selected_news_ids):
    contexts_by_news = defaultdict(list)
    with open(context_csv_path, "r", encoding="utf-8-sig", newline="") as file:
        reader = csv.DictReader(file)
        order_by_news = defaultdict(int)
        for row in reader:
            news_id = (row.get("news_id") or "").strip()
            if news_id not in selected_news_ids:
                continue
            order_by_news[news_id] += 1
            contexts_by_news[news_id].append(
                {
                    "context_id": (row.get("context_id") or "").strip(),
                    "publish_time": (row.get("publish_time") or "").strip(),
                    "tgt_id": (row.get("tgt_id") or "").strip(),
                    "user_id": (row.get("user_id") or "").strip(),
                    "content": (row.get("content") or "").strip(),
                    "order": order_by_news[news_id],
                }
            )
    return contexts_by_news


def build_event_sample(news_row, contexts, user_map):
    news_id = (news_row.get("news_id") or "").strip()
    source_dt = parse_time(news_row.get("publish_time")) or datetime(1970, 1, 1, tzinfo=timezone.utc)
    root_created_at = format_twitter_time(source_dt)
    root_user = default_user(
        screen_name=(news_row.get("platform") or "").strip(),
        display_name=(news_row.get("platform") or "").strip(),
        created_at=root_created_at,
    )

    sample = [
        {
            "id_str": news_id,
            "text": build_source_text(news_row),
            "created_at": root_created_at,
            "in_reply_to_status_id_str": None,
            "user": root_user,
        }
    ]

    valid_context_ids = {context["context_id"] for context in contexts if context["context_id"]}
    for context in contexts:
        parsed_context_time = parse_time(context["publish_time"]) or source_dt
        base_time = max(parsed_context_time, source_dt)
        created_at = format_twitter_time(base_time + timedelta(seconds=context["order"]))
        user = user_map.get(context["user_id"]) or default_user(
            screen_name=context["user_id"],
            display_name=context["user_id"],
            created_at="",
        )
        parent_id = context["tgt_id"] if context["tgt_id"] in valid_context_ids else news_id
        sample.append(
            {
                "id_str": context["context_id"] or f"{news_id}_ctx_{context['order']}",
                "text": context["content"],
                "created_at": created_at,
                "in_reply_to_status_id_str": parent_id,
                "user": user,
            }
        )

    return sample


def write_split(output_path, samples):
    os.makedirs(os.path.dirname(output_path), exist_ok=True)
    with open(output_path, "w", encoding="utf-8") as writer:
        for sample in samples:
            writer.write(json.dumps(sample, ensure_ascii=False))
            writer.write("\n")


def main():
    args = parse_args()
    news_csv_path = os.path.join(args.weibo_dir, "news.csv")
    context_csv_path = os.path.join(args.weibo_dir, "social_context.csv")
    user_csv_path = os.path.join(args.weibo_dir, "user.csv")

    news_rows, raw_label_totals = load_eligible_news(news_csv_path)
    context_counts = count_contexts(context_csv_path, set(news_rows))
    split_assignments, manifest = choose_news_ids(news_rows, context_counts, args.min_nodes, args.seed)
    selected_news_ids = {
        news_id for split_news_ids in split_assignments.values() for news_id in split_news_ids
    }
    contexts_by_news = load_selected_contexts(context_csv_path, selected_news_ids)
    user_map = build_user_map(user_csv_path)

    label_map = {}
    split_samples = {split_name: [] for split_name in TARGET_SPLITS}
    for split_name, news_ids in split_assignments.items():
        for news_id in news_ids:
            news_row = news_rows[news_id]
            sample = build_event_sample(news_row, contexts_by_news.get(news_id, []), user_map)
            split_samples[split_name].append(sample)
            label_map[news_id] = LABEL_MAPPING[(news_row.get("label") or "").strip()]

    write_split(os.path.join(args.output_dir, "train.data.jsonl"), split_samples["train"])
    write_split(os.path.join(args.output_dir, "dev.data.jsonl"), split_samples["dev"])
    write_split(os.path.join(args.output_dir, "test.data.jsonl"), split_samples["test"])

    with open(os.path.join(args.output_dir, "label.json"), "w", encoding="utf-8") as file:
        json.dump(label_map, file, ensure_ascii=False, indent=2)

    manifest.update(
        {
            "generated_at": datetime.now(timezone.utc).isoformat(timespec="seconds"),
            "seed": args.seed,
            "min_nodes": args.min_nodes,
            "raw_binary_label_distribution": raw_label_totals,
            "split_sizes": {split_name: len(samples) for split_name, samples in split_samples.items()},
        }
    )
    with open(os.path.join(args.output_dir, "manifest.json"), "w", encoding="utf-8") as file:
        json.dump(manifest, file, ensure_ascii=False, indent=2)

    print(f"prepared weibo dataset at: {os.path.abspath(args.output_dir)}")
    for split_name in ("train", "dev", "test"):
        print(f"{split_name}: {len(split_samples[split_name])}")


if __name__ == "__main__":
    main()
