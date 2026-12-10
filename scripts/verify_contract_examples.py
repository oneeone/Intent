#!/usr/bin/env python3
"""校验 contracts/examples 下的样例是否符合 contracts/schemas 下的 JSON Schema。

契约冻结后（IF-01/IF-02/IF-03/IF-04/IF-06/IF-08），样例是下游唯一的对照物。
样例和 schema 一旦漂移，两端实现就会按不同的规则编码，所以这里做成 CI 的机械检查。

用法：
    python scripts/verify_contract_examples.py
退出码 0 表示全部通过，1 表示有样例不符合或配对缺失。
"""

from __future__ import annotations

import json
import sys
from pathlib import Path

try:
    from jsonschema import Draft202012Validator
except ImportError:  # pragma: no cover
    print("缺少 jsonschema，先执行 pip install jsonschema", file=sys.stderr)
    raise SystemExit(2)

ROOT = Path(__file__).resolve().parent.parent
SCHEMA_DIR = ROOT / "contracts" / "schemas"
EXAMPLE_DIR = ROOT / "contracts" / "examples"

# schema 与样例的对应关系。一个 schema 可以有多份样例，例如 api-envelope 覆盖
# 请求、响应、错误和鉴权四类载荷。
PAIRS: dict[str, list[str]] = {
    "notification-envelope.schema.json": ["notification-envelope.json"],
    "rule.schema.json": ["rule.json"],
    "rule-draft.schema.json": ["rule-draft.json"],
    "decision-result.schema.json": ["decision-result.json"],
    "correction-event.schema.json": ["correction-event.json"],
    # classify-request.json 是请求体，不属于 api-envelope（响应信封），当前也没有独立 schema。
    # 请求结构由 contracts/openapi/intent-api.yaml 约束，归 IF-07 范围，此处不校验。
    "api-envelope.schema.json": [
        "classify-response.json",
        "compile-response.json",
        "error-response.json",
        "auth-response.json",
    ],
}


def main() -> int:
    if not SCHEMA_DIR.is_dir() or not EXAMPLE_DIR.is_dir():
        print(f"找不到契约目录：{SCHEMA_DIR} / {EXAMPLE_DIR}", file=sys.stderr)
        return 1

    failures: list[str] = []
    checked = 0

    for schema_name, example_names in PAIRS.items():
        schema_path = SCHEMA_DIR / schema_name
        if not schema_path.exists():
            failures.append(f"缺少 schema：{schema_name}")
            continue

        schema = json.loads(schema_path.read_text(encoding="utf-8"))
        validator = Draft202012Validator(schema)

        for example_name in example_names:
            example_path = EXAMPLE_DIR / example_name
            if not example_path.exists():
                failures.append(f"{schema_name} 缺少样例：{example_name}")
                continue

            example = json.loads(example_path.read_text(encoding="utf-8"))
            errors = sorted(validator.iter_errors(example), key=lambda e: list(e.path))
            checked += 1

            if not errors:
                print(f"OK   {example_name} -> {schema_name}")
                continue

            print(f"FAIL {example_name} -> {schema_name}", file=sys.stderr)
            for error in errors[:5]:
                location = "/" + "/".join(str(p) for p in error.path)
                failures.append(f"  {example_name} 在 {location} 不符合：{error.message}")

    # 反向检查：schema 目录里每个 schema 都要有样例，否则下游没有可对照的实例。
    mapped = set(PAIRS)
    for schema_path in sorted(SCHEMA_DIR.glob("*.schema.json")):
        if schema_path.name not in mapped:
            failures.append(f"{schema_path.name} 没有配任何样例，需在 PAIRS 里补上")

    print(f"\n共校验 {checked} 份样例")
    if failures:
        print("发现 %d 个问题：" % len(failures), file=sys.stderr)
        for failure in failures:
            print(failure, file=sys.stderr)
        return 1

    print("全部通过")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
