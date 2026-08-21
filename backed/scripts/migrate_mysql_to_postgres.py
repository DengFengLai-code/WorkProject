#!/usr/bin/env python3
"""Copy the production MySQL data into the PostgreSQL schema.

The script intentionally aborts unless the PostgreSQL target tables are empty.
It copies only the tables used by the report application and preserves IDs and
password hashes, so existing employee passwords continue to work.
"""

from __future__ import annotations

import argparse
import getpass
import json
import sys
from typing import Any

import pymysql
import psycopg2
from psycopg2 import sql
from psycopg2.extras import Json


TABLES = [
    "department",
    "sys_user",
    "sales_daily_report",
    "manager_daily_report",
    "sales_business_report",
    "employee_daily_evaluation",
    "app_data_migration",
]
JSON_COLUMNS = {"key_service_customers", "team_work_items"}


def mysql_columns(conn, table: str) -> list[str]:
    with conn.cursor() as cur:
        cur.execute(f"SHOW COLUMNS FROM `{table}`")
        return [row[0] for row in cur.fetchall()]


def pg_columns(conn, table: str) -> set[str]:
    with conn.cursor() as cur:
        cur.execute(
            "SELECT column_name FROM information_schema.columns "
            "WHERE table_schema = 'public' AND table_name = %s",
            (table,),
        )
        return {row[0] for row in cur.fetchall()}


def pg_count(conn, table: str) -> int:
    with conn.cursor() as cur:
        cur.execute(sql.SQL("SELECT COUNT(*) FROM public.{} ").format(sql.Identifier(table)))
        return int(cur.fetchone()[0])


def convert_value(column: str, value: Any) -> Any:
    if value is None or column not in JSON_COLUMNS:
        return value
    if isinstance(value, (bytes, bytearray)):
        value = value.decode("utf-8")
    if isinstance(value, str):
        try:
            return Json(json.loads(value))
        except json.JSONDecodeError:
            return Json(value)
    return Json(value)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--mysql-host", default="127.0.0.1")
    parser.add_argument("--mysql-port", type=int, default=3306)
    parser.add_argument("--mysql-user", default="root")
    parser.add_argument("--mysql-database", default="daily_report_management")
    parser.add_argument("--pg-host", default="127.0.0.1")
    parser.add_argument("--pg-port", type=int, default=5432)
    parser.add_argument("--pg-user", default="report_app")
    parser.add_argument("--pg-database", default="daily_report_management")
    parser.add_argument(
        "--pg-sslmode",
        default="disable",
        choices=("disable", "allow", "prefer", "require", "verify-ca", "verify-full"),
        help="PostgreSQL SSL mode; local migration defaults to disable",
    )
    parser.add_argument("--apply", action="store_true", help="perform the migration")
    args = parser.parse_args()

    if not args.apply:
        print("预览模式：未写入任何数据。确认备份后请加 --apply 执行迁移。")

    mysql_password = getpass.getpass("MySQL root 密码: ")
    pg_password = getpass.getpass("PostgreSQL report_app 密码: ")

    source = pymysql.connect(
        host=args.mysql_host,
        port=args.mysql_port,
        user=args.mysql_user,
        password=mysql_password,
        database=args.mysql_database,
        charset="utf8mb4",
        cursorclass=pymysql.cursors.Cursor,
        # The local MySQL instance does not require TLS.  Explicitly disable
        # it so PyMySQL does not try to parse unrelated Windows certificates.
        ssl_disabled=True,
    )
    target = psycopg2.connect(
        host=args.pg_host,
        port=args.pg_port,
        user=args.pg_user,
        password=pg_password,
        dbname=args.pg_database,
        sslmode=args.pg_sslmode,
    )
    target.autocommit = False

    try:
        target_counts = {table: pg_count(target, table) for table in TABLES}
        non_empty = {table: count for table, count in target_counts.items() if count}
        if non_empty:
            raise RuntimeError(
                f"PostgreSQL 目标表不是空的，已停止，未写入任何数据: {non_empty}"
            )

        plans: dict[str, tuple[list[str], list[str]]] = {}
        for table in TABLES:
            source_cols = mysql_columns(source, table)
            target_cols = pg_columns(target, table)
            columns = [column for column in source_cols if column in target_cols]
            if not columns:
                raise RuntimeError(f"表 {table} 没有可迁移的共同字段")
            plans[table] = (source_cols, columns)
            print(f"{table}: {len(columns)} 个字段")

        if not args.apply:
            return 0

        # Self-referencing business versions may refer to a later row. Insert
        # them with a null previous_version_id, then restore that field below.
        deferred_previous: list[tuple[int, int]] = []
        for table in TABLES:
            _, columns = plans[table]
            select_sql = "SELECT " + ", ".join(f"`{column}`" for column in columns)
            select_sql += f" FROM `{table}`"
            with source.cursor() as source_cur:
                source_cur.execute(select_sql)
                rows = source_cur.fetchall()
            if not rows:
                print(f"{table}: 0 行")
                continue

            insert_columns = list(columns)
            if table == "sales_business_report" and "previous_version_id" in insert_columns:
                insert_columns.remove("previous_version_id")
            placeholders = sql.SQL(", ").join(sql.Placeholder() for _ in insert_columns)
            statement = sql.SQL("INSERT INTO public.{} ({}) VALUES ({})").format(
                sql.Identifier(table),
                sql.SQL(", ").join(sql.Identifier(column) for column in insert_columns),
                placeholders,
            )
            index_map = {column: index for index, column in enumerate(columns)}
            with target.cursor() as target_cur:
                for row in rows:
                    values = [
                        convert_value(column, row[index_map[column]])
                        for column in insert_columns
                    ]
                    target_cur.execute(statement, values)
                    if table == "sales_business_report" and "previous_version_id" in columns:
                        previous_id = row[index_map["previous_version_id"]]
                        record_id = row[index_map["id"]]
                        if previous_id is not None:
                            deferred_previous.append((record_id, previous_id))
            print(f"{table}: {len(rows)} 行")

        if deferred_previous:
            with target.cursor() as target_cur:
                for record_id, previous_id in deferred_previous:
                    target_cur.execute(
                        "UPDATE public.sales_business_report "
                        "SET previous_version_id = %s WHERE id = %s",
                        (previous_id, record_id),
                    )

        with target.cursor() as target_cur:
            for table in TABLES:
                if "id" in pg_columns(target, table):
                    target_cur.execute(
                        "SELECT setval(pg_get_serial_sequence(%s, 'id'), "
                        "COALESCE((SELECT MAX(id) FROM public." + table + "), 1), true)",
                        (f"public.{table}",),
                    )
        target.commit()
        print("迁移完成。")
        return 0
    except Exception:
        target.rollback()
        raise
    finally:
        source.close()
        target.close()


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as exc:
        print(f"迁移失败: {exc}", file=sys.stderr)
        raise SystemExit(1)
