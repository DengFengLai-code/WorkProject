-- 日报管理系统测试数据：仅追加，不覆盖已有日报。
-- 可重复执行：日报由唯一键忽略重复；业务使用固定 business_key 避免重复插入。
USE daily_report_management;

INSERT IGNORE INTO sales_daily_report (
    user_id, report_date, work_start_time, work_end_time,
    phone_call_count, phone_call_minutes, phone_call_remark,
    wechat_contact_count, wechat_contact_minutes, wechat_contact_remark,
    customer_visit_count, customer_visit_minutes, customer_visit_remark,
    lead_search_count, lead_search_minutes, lead_search_remark,
    strengths, improvements, key_service_customers, status, submitted_at
) VALUES
(9,  DATE_SUB(CURDATE(), INTERVAL 7 DAY), '09:00', '17:30', 86, 185, '完成老客户回访，重点确认续费意向', 18, 92, '向三家客户发送方案报价', 2, 95, '拜访测试客户上海云境科技', 24, 62, '补充人工智能行业名单', '电话沟通目标完成，能及时记录客户需求。', '客户拜访数量偏少，明日优先安排线下拜访。', JSON_ARRAY(JSON_OBJECT('companyName','测试-上海云境科技有限公司','startTime','14:00','endTime','14:45','serviceContent','演示知识产权服务方案，确认高企申报需求','serviceResult','客户要求本周提供正式报价')), 'SUBMITTED', NOW()),
(9,  DATE_SUB(CURDATE(), INTERVAL 4 DAY), '09:10', '17:40', 103, 210, '集中跟进前期询价客户', 23, 106, '发送合同条款与服务清单', 1, 55, '回访华泽网络科技', 30, 75, '新增制造业客户名单', '持续跟进节奏较好，电话有效沟通较多。', '报价后的回访要更及时。', JSON_ARRAY(JSON_OBJECT('companyName','测试-华泽网络科技有限公司','startTime','15:10','endTime','16:05','serviceContent','确认软件著作权申请数量和报价','serviceResult','客户计划下周安排负责人确认')), 'SUBMITTED', NOW()),
(10, DATE_SUB(CURDATE(), INTERVAL 7 DAY), '09:00', '17:20', 72, 160, '完成重点客户首轮沟通', 27, 115, '微信跟进资料补充情况', 2, 88, '拜访园区企业', 20, 50, '筛选新能源企业名单', '客户微信沟通反馈及时。', '需要提升电话沟通转化率。', JSON_ARRAY(JSON_OBJECT('companyName','测试-启航新能源有限公司','startTime','10:20','endTime','11:05','serviceContent','介绍高新技术企业认定服务','serviceResult','客户同意准备基础资料')), 'SUBMITTED', NOW()),
(10, DATE_SUB(CURDATE(), INTERVAL 3 DAY), '09:05', '17:35', 94, 198, '跟进专利申请续费客户', 19, 94, '提醒客户确认合同版本', 1, 46, '拜访测试客户博远智能', 28, 70, '查找工业自动化企业', '能主动推动客户确认下一步计划。', '拜访前资料准备还可以更充分。', JSON_ARRAY(JSON_OBJECT('companyName','测试-博远智能装备有限公司','startTime','13:30','endTime','14:16','serviceContent','沟通发明专利布局和费用方案','serviceResult','客户要求补充案例材料')), 'SUBMITTED', NOW()),
(11, DATE_SUB(CURDATE(), INTERVAL 6 DAY), '09:00', '17:30', 116, 238, '高频跟进重点商机', 15, 75, '发送高企申报资料清单', 1, 52, '拜访文创园客户', 35, 80, '整理园区企业名单', '当天电话沟通量完成较好。', '对客户异议的记录需要更细化。', JSON_ARRAY(JSON_OBJECT('companyName','测试-星河文化科技有限公司','startTime','14:10','endTime','15:02','serviceContent','沟通高企申报条件及预计周期','serviceResult','客户计划本月启动申报')), 'SUBMITTED', NOW()),
(11, DATE_SUB(CURDATE(), INTERVAL 2 DAY), '09:15', '17:45', 89, 192, '回访上周报价客户', 31, 120, '微信核对项目预算', 2, 90, '拜访测试客户锐行', 26, 64, '补充生物科技行业名单', '微信沟通效率较高，客户回复集中。', '电话沟通需要更聚焦决策人。', JSON_ARRAY(JSON_OBJECT('companyName','测试-锐行生物科技有限公司','startTime','10:00','endTime','10:45','serviceContent','确认专利检索服务范围','serviceResult','客户确认先做初步检索')), 'SUBMITTED', NOW()),
(12, DATE_SUB(CURDATE(), INTERVAL 6 DAY), '09:10', '17:40', 68, 150, '电话确认客户需求', 22, 98, '跟进服务合同审批', 3, 120, '走访科技园企业', 19, 48, '筛选软件企业名单', '客户拜访有明确产出。', '电话数量低于目标，需提前安排外呼时段。', JSON_ARRAY(JSON_OBJECT('companyName','测试-启明软件有限公司','startTime','13:50','endTime','14:30','serviceContent','讲解软著登记流程及周期','serviceResult','客户提供拟登记软件清单')), 'SUBMITTED', NOW()),
(12, DATE_SUB(CURDATE(), INTERVAL 1 DAY), '09:00', '17:30', 98, 205, '重点推进合同签署', 25, 112, '同步项目进度与资料', 1, 48, '拜访测试客户泽维', 29, 69, '扩展数字营销客户名单', '合同推进较顺利，能够及时协调客户。', '需要加强新增客户首轮筛选。', JSON_ARRAY(JSON_OBJECT('companyName','测试-泽维数字科技有限公司','startTime','15:00','endTime','15:48','serviceContent','沟通商标注册组合服务','serviceResult','客户确认下周签订服务合同')), 'SUBMITTED', NOW()),
(13, DATE_SUB(CURDATE(), INTERVAL 5 DAY), '09:00', '17:25', 110, 228, '集中回访存量客户', 17, 82, '补发报价方案', 2, 86, '拜访测试客户朗程', 22, 55, '整理医疗器械企业名单', '电话沟通覆盖面广，客户需求分类清晰。', '报价后需要增加二次提醒。', JSON_ARRAY(JSON_OBJECT('companyName','测试-朗程医疗器械有限公司','startTime','11:00','endTime','11:43','serviceContent','沟通医疗器械专利布局服务','serviceResult','客户安排技术负责人参加下次沟通')), 'SUBMITTED', NOW()),
(13, DATE_SUB(CURDATE(), INTERVAL 2 DAY), '09:05', '17:35', 77, 171, '跟进高价值客户', 29, 126, '微信确认报价及时间安排', 2, 104, '拜访测试客户海川', 32, 77, '查找跨境电商企业', '重点客户服务内容完整，记录清楚。', '客户拜访后的跟进节奏可以再快一些。', JSON_ARRAY(JSON_OBJECT('companyName','测试-海川跨境电子商务有限公司','startTime','14:20','endTime','15:12','serviceContent','介绍海外商标注册服务方案','serviceResult','客户接受报价，待确认国家范围')), 'SUBMITTED', NOW()),
(15, DATE_SUB(CURDATE(), INTERVAL 5 DAY), '09:00', '17:30', 105, 216, '电话确认续费和新需求', 21, 97, '发送服务报价与案例', 1, 50, '拜访测试客户东澜', 27, 65, '补充一部目标客户', '外呼完成度高，能准确识别客户需求。', '线下拜访目标需要提前锁定。', JSON_ARRAY(JSON_OBJECT('companyName','测试-东澜环保科技有限公司','startTime','10:30','endTime','11:20','serviceContent','沟通环保专利申请服务','serviceResult','客户要求发送项目报价单')), 'SUBMITTED', NOW()),
(15, DATE_SUB(CURDATE(), INTERVAL 1 DAY), '09:10', '17:40', 121, 244, '集中跟进意向客户', 26, 118, '确认合同签订时间', 2, 96, '拜访测试客户明珩', 33, 78, '整理机械制造企业名单', '电话沟通数量和质量均有提升。', '可进一步增加客户转介绍邀约。', JSON_ARRAY(JSON_OBJECT('companyName','测试-明珩机械制造有限公司','startTime','14:00','endTime','14:48','serviceContent','沟通实用新型专利批量申请','serviceResult','客户确认提供技术交底资料')), 'SUBMITTED', NOW()),
(16, DATE_SUB(CURDATE(), INTERVAL 4 DAY), '09:00', '17:30', 82, 177, '回访本月新增线索', 30, 132, '微信补充客户资料', 1, 44, '拜访测试客户森达', 31, 74, '筛选智能制造名单', '客户资料收集比较完整。', '需提高首轮电话沟通的有效提问。', JSON_ARRAY(JSON_OBJECT('companyName','测试-森达智能科技有限公司','startTime','15:05','endTime','15:49','serviceContent','介绍高企认定与专利组合服务','serviceResult','客户预计月底确定合作')), 'SUBMITTED', NOW()),
(16, DATE_SUB(CURDATE(), INTERVAL 1 DAY), '09:05', '17:35', 96, 201, '推进待签约业务', 24, 108, '客户微信确认付款节点', 2, 88, '拜访测试客户元矩', 25, 60, '新增人工智能企业名单', '能积极推进客户决策，沟通结果明确。', '名单整理可以按照行业优先级分类。', JSON_ARRAY(JSON_OBJECT('companyName','测试-元矩人工智能有限公司','startTime','11:10','endTime','11:54','serviceContent','沟通软件著作权登记套餐','serviceResult','客户确认本周支付首款')), 'SUBMITTED', NOW()),
(17, DATE_SUB(CURDATE(), INTERVAL 3 DAY), '09:00', '17:30', 91, 189, '回访已报价客户', 20, 90, '沟通合同和付款安排', 2, 98, '拜访测试客户华声', 23, 58, '查找新材料企业名单', '客户异议处理较耐心。', '要及时沉淀行业客户常见问题。', JSON_ARRAY(JSON_OBJECT('companyName','测试-华声新材料有限公司','startTime','13:00','endTime','13:49','serviceContent','讲解商标与专利联合保护方案','serviceResult','客户要求下周进行二次沟通')), 'SUBMITTED', NOW()),
(18, DATE_SUB(CURDATE(), INTERVAL 4 DAY), '09:00', '17:25', 74, 158, '初步筛选新线索', 28, 122, '微信沟通初步服务需求', 3, 118, '拜访测试客户联策', 38, 86, '扩展企业服务客户名单', '客户拜访和名单查找完成较好。', '电话沟通时需加强服务价值表达。', JSON_ARRAY(JSON_OBJECT('companyName','测试-联策企业服务有限公司','startTime','10:15','endTime','10:58','serviceContent','介绍企业知识产权顾问服务','serviceResult','客户愿意安排负责人进一步沟通')), 'SUBMITTED', NOW()),
(18, DATE_SUB(CURDATE(), INTERVAL 1 DAY), '09:10', '17:40', 112, 230, '持续跟进重点商机', 16, 78, '补充报价明细与案例', 1, 45, '拜访测试客户诺安', 30, 72, '筛选信息技术企业', '重点客户跟进较深入，结果记录完整。', '客户微信回复需设置提醒持续跟进。', JSON_ARRAY(JSON_OBJECT('companyName','测试-诺安信息技术有限公司','startTime','14:30','endTime','15:15','serviceContent','沟通高企申报与软著登记组合方案','serviceResult','客户计划本周内部评估')), 'SUBMITTED', NOW());

INSERT IGNORE INTO sales_business_report (
    business_key, user_id, report_date, version_no, previous_version_id, change_type,
    customer_name, business_type, unit_price, amount, contribution_amount,
    expected_completion_date, is_completed
) VALUES
('10000000-0000-4000-8000-000000000001', 9,  DATE_SUB(CURDATE(), INTERVAL 7 DAY), 1, NULL, 'NEW',      '测试-上海云境科技有限公司', '高新技术企业认定', '服务费 15000 元', 15000.00, 4500.00, '本月底', 0),
('10000000-0000-4000-8000-000000000002', 9,  DATE_SUB(CURDATE(), INTERVAL 4 DAY), 1, NULL, 'NEW',      '测试-华泽网络科技有限公司', '软件著作权登记', '1500 元/件', 9000.00, 2700.00, '9月10日', 0),
('10000000-0000-4000-8000-000000000003', 10, DATE_SUB(CURDATE(), INTERVAL 7 DAY), 1, NULL, 'NEW',      '测试-启航新能源有限公司', '高新技术企业认定', '服务费 18000 元', 18000.00, 5400.00, '下月初', 0),
('10000000-0000-4000-8000-000000000004', 10, DATE_SUB(CURDATE(), INTERVAL 3 DAY), 1, NULL, 'NEW',      '测试-博远智能装备有限公司', '发明专利申请', '6500 元/件', 13000.00, 3900.00, '9月15日', 0),
('10000000-0000-4000-8000-000000000005', 11, DATE_SUB(CURDATE(), INTERVAL 6 DAY), 1, NULL, 'NEW',      '测试-星河文化科技有限公司', '高新技术企业认定', '服务费 16000 元', 16000.00, 4800.00, '本月25日', 0),
('10000000-0000-4000-8000-000000000006', 11, DATE_SUB(CURDATE(), INTERVAL 2 DAY), 1, NULL, 'NEW',      '测试-锐行生物科技有限公司', '专利检索分析', '服务费 3000 元', 3000.00, 900.00, '8月28日', 1),
('10000000-0000-4000-8000-000000000007', 12, DATE_SUB(CURDATE(), INTERVAL 6 DAY), 1, NULL, 'NEW',      '测试-启明软件有限公司', '软件著作权登记', '1200 元/件', 7200.00, 2160.00, '9月5日', 0),
('10000000-0000-4000-8000-000000000008', 12, DATE_SUB(CURDATE(), INTERVAL 1 DAY), 1, NULL, 'NEW',      '测试-泽维数字科技有限公司', '商标注册', '1800 元/类', 5400.00, 1620.00, '9月1日', 0),
('10000000-0000-4000-8000-000000000009', 13, DATE_SUB(CURDATE(), INTERVAL 5 DAY), 1, NULL, 'NEW',      '测试-朗程医疗器械有限公司', '发明专利申请', '8000 元/件', 24000.00, 7200.00, '10月中旬', 0),
('10000000-0000-4000-8000-000000000010', 13, DATE_SUB(CURDATE(), INTERVAL 2 DAY), 1, NULL, 'NEW',      '测试-海川跨境电子商务有限公司', '海外商标注册', '3500 元/国', 10500.00, 3150.00, '9月20日', 0),
('10000000-0000-4000-8000-000000000011', 15, DATE_SUB(CURDATE(), INTERVAL 5 DAY), 1, NULL, 'NEW',      '测试-东澜环保科技有限公司', '实用新型专利', '3500 元/件', 7000.00, 2100.00, '9月12日', 0),
('10000000-0000-4000-8000-000000000012', 15, DATE_SUB(CURDATE(), INTERVAL 1 DAY), 1, NULL, 'NEW',      '测试-明珩机械制造有限公司', '实用新型专利', '3200 元/件', 16000.00, 4800.00, '9月18日', 0),
('10000000-0000-4000-8000-000000000013', 16, DATE_SUB(CURDATE(), INTERVAL 4 DAY), 1, NULL, 'NEW',      '测试-森达智能科技有限公司', '高新技术企业认定', '服务费 20000 元', 20000.00, 6000.00, '本月底', 0),
('10000000-0000-4000-8000-000000000014', 16, DATE_SUB(CURDATE(), INTERVAL 1 DAY), 1, NULL, 'NEW',      '测试-元矩人工智能有限公司', '软件著作权登记', '1400 元/件', 8400.00, 2520.00, '9月8日', 1),
('10000000-0000-4000-8000-000000000015', 17, DATE_SUB(CURDATE(), INTERVAL 3 DAY), 1, NULL, 'NEW',      '测试-华声新材料有限公司', '商标注册', '1500 元/类', 6000.00, 1800.00, '9月6日', 0),
('10000000-0000-4000-8000-000000000016', 18, DATE_SUB(CURDATE(), INTERVAL 4 DAY), 1, NULL, 'NEW',      '测试-联策企业服务有限公司', '知识产权顾问服务', '服务费 12000 元', 12000.00, 3600.00, '9月15日', 0),
('10000000-0000-4000-8000-000000000017', 18, DATE_SUB(CURDATE(), INTERVAL 1 DAY), 1, NULL, 'NEW',      '测试-诺安信息技术有限公司', '高新技术企业认定', '服务费 18000 元', 18000.00, 5400.00, '9月25日', 0);

SELECT '测试数据写入完成' AS message,
       (SELECT COUNT(*) FROM sales_daily_report WHERE report_date >= DATE_SUB(CURDATE(), INTERVAL 7 DAY)) AS recent_daily_reports,
       (SELECT COUNT(*) FROM sales_business_report WHERE business_key LIKE '10000000-0000-4000-8000-%') AS test_businesses;
