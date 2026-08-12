-- 日报管理系统：清理旧测试账号以及初始化生成的模拟展示数据。
-- 仅匹配明确的旧账号和“模拟数据”标记，不影响真实员工手工填写的数据。
-- MySQL 5.7+ 可执行；建议执行前备份数据库。

START TRANSACTION;

CREATE TEMPORARY TABLE demo_user_ids (
    id BIGINT PRIMARY KEY
);

INSERT INTO demo_user_ids (id)
SELECT id
FROM sys_user
WHERE username IN ('sales', 'sales2', 'sales3', 'sales4', 'sales5', 'manager', 'gm');

-- 评价表同时关联被评价人和评价人，因此优先分两步清理。
-- MySQL 5.7 的临时表不能在同一语句中打开两次。
DELETE evaluation
FROM employee_daily_evaluation evaluation
JOIN demo_user_ids demo_user ON demo_user.id = evaluation.user_id;

DELETE evaluation
FROM employee_daily_evaluation evaluation
JOIN demo_user_ids demo_user ON demo_user.id = evaluation.evaluator_id;

-- 先断开业务版本的自引用，再删除测试账号的全部业务记录。
UPDATE sales_business_report child_record
JOIN sales_business_report parent_record ON parent_record.id = child_record.previous_version_id
JOIN demo_user_ids demo_user ON demo_user.id = parent_record.user_id
SET child_record.previous_version_id = NULL;

DELETE business_record
FROM sales_business_report business_record
JOIN demo_user_ids demo_user ON demo_user.id = business_record.user_id;

DELETE daily_report
FROM sales_daily_report daily_report
JOIN demo_user_ids demo_user ON demo_user.id = daily_report.user_id;

DELETE daily_report
FROM manager_daily_report daily_report
JOIN demo_user_ids demo_user ON demo_user.id = daily_report.user_id;

DELETE user_record
FROM sys_user user_record
JOIN demo_user_ids demo_user ON demo_user.id = user_record.id;

-- 清理给真实员工生成的模拟展示数据；保留员工账号本身。
UPDATE sales_business_report child_record
JOIN sales_business_report parent_record ON parent_record.id = child_record.previous_version_id
SET child_record.previous_version_id = NULL
WHERE parent_record.customer_name LIKE '模拟客户-%';

DELETE FROM sales_business_report
WHERE customer_name LIKE '模拟客户-%';

DELETE FROM sales_daily_report
WHERE phone_call_remark LIKE '模拟数据：%';

DELETE FROM manager_daily_report
WHERE phone_call_remark LIKE '模拟数据：%';

DROP TEMPORARY TABLE demo_user_ids;

COMMIT;

-- 执行结果检查：旧账号应为 0，以下列表只应显示正式员工。
SELECT COUNT(*) AS remaining_demo_users
FROM sys_user
WHERE username IN ('sales', 'sales2', 'sales3', 'sales4', 'sales5', 'manager', 'gm');

SELECT id, username, display_name, role_code, position_name, status
FROM sys_user
ORDER BY status DESC, id;
