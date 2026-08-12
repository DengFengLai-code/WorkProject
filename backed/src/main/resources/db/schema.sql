-- 日报管理系统核心表，兼容 MySQL 5.7

CREATE TABLE IF NOT EXISTS department (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(64) NOT NULL,
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用，0已删除',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_department_name (name),
    KEY idx_department_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='部门';

CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(64) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(64) NOT NULL,
    role_code VARCHAR(32) NOT NULL COMMENT 'SALESPERSON/MANAGER/GENERAL_MANAGER',
    position_name VARCHAR(64) NOT NULL DEFAULT '销售',
    department_id BIGINT NULL,
    status TINYINT NOT NULL DEFAULT 1,
    departed_at DATETIME NULL,
    last_login_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_username (username),
    KEY idx_user_role_status (role_code, status),
    KEY idx_user_department_status (department_id, status),
    CONSTRAINT fk_user_department FOREIGN KEY (department_id) REFERENCES department (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='登录账号';

CREATE TABLE IF NOT EXISTS app_data_migration (
    migration_key VARCHAR(100) PRIMARY KEY,
    applied_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='一次性数据初始化记录';

CREATE TABLE IF NOT EXISTS employee_daily_evaluation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    evaluation_date DATE NOT NULL,
    evaluator_id BIGINT NOT NULL,
    rating VARCHAR(20) NOT NULL COMMENT 'EXCELLENT/QUALIFIED/UNQUALIFIED',
    evaluated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_employee_evaluation_user_date (user_id, evaluation_date),
    KEY idx_employee_evaluation_date (evaluation_date),
    CONSTRAINT fk_employee_evaluation_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT fk_employee_evaluation_evaluator FOREIGN KEY (evaluator_id) REFERENCES sys_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='总经理每日员工评价';

CREATE TABLE IF NOT EXISTS sales_daily_report (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    report_date DATE NOT NULL,
    work_start_time TIME NOT NULL,
    work_end_time TIME NOT NULL,
    phone_call_count INT NOT NULL DEFAULT 0,
    phone_call_minutes INT NOT NULL DEFAULT 0,
    phone_call_remark VARCHAR(500) NULL,
    wechat_contact_count INT NOT NULL DEFAULT 0,
    wechat_contact_minutes INT NOT NULL DEFAULT 0,
    wechat_contact_remark VARCHAR(500) NULL,
    customer_visit_count INT NOT NULL DEFAULT 0,
    customer_visit_minutes INT NOT NULL DEFAULT 0,
    customer_visit_remark VARCHAR(500) NULL,
    lead_search_count INT NOT NULL DEFAULT 0,
    lead_search_minutes INT NOT NULL DEFAULT 0,
    lead_search_remark VARCHAR(500) NULL,
    strengths VARCHAR(1000) NULL,
    improvements VARCHAR(1000) NULL,
    key_service_customers JSON NOT NULL COMMENT '重点服务客户列表',
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    submitted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_sales_daily_user_date (user_id, report_date),
    KEY idx_sales_daily_date (report_date),
    CONSTRAINT fk_sales_daily_user FOREIGN KEY (user_id) REFERENCES sys_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='业务员日报前两部分：工作量和重点服务客户';

CREATE TABLE IF NOT EXISTS sales_business_report (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    business_key CHAR(36) NOT NULL COMMENT '同一业务所有版本共用的稳定编号',
    user_id BIGINT NOT NULL,
    report_date DATE NOT NULL COMMENT '本版本写入日报的日期',
    version_no INT NOT NULL DEFAULT 1,
    previous_version_id BIGINT NULL,
    change_type VARCHAR(20) NOT NULL COMMENT 'NEW/UPDATE/COMPLETE/REOPEN',
    customer_name VARCHAR(200) NOT NULL,
    business_type VARCHAR(200) NOT NULL,
    unit_price VARCHAR(200) NULL,
    amount DECIMAL(14,2) NOT NULL DEFAULT 0,
    contribution_amount DECIMAL(14,2) NOT NULL DEFAULT 0,
    expected_completion_date VARCHAR(100) NULL,
    is_completed TINYINT NOT NULL DEFAULT 0 COMMENT '0未完成，1已完结',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_business_version (business_key, version_no),
    KEY idx_business_user_status (user_id, is_completed),
    KEY idx_business_user_date (user_id, report_date),
    KEY idx_business_previous (previous_version_id),
    CONSTRAINT fk_business_version_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT fk_business_version_previous FOREIGN KEY (previous_version_id) REFERENCES sales_business_report (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='业务版本记录：修改和完结均新增版本，不覆盖历史';

CREATE TABLE IF NOT EXISTS manager_daily_report (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    report_date DATE NOT NULL,
    work_start_time TIME NOT NULL,
    work_end_time TIME NOT NULL,
    phone_call_count INT NOT NULL DEFAULT 0,
    phone_call_minutes INT NOT NULL DEFAULT 0,
    phone_call_remark VARCHAR(500) NULL,
    wechat_contact_count INT NOT NULL DEFAULT 0,
    wechat_contact_minutes INT NOT NULL DEFAULT 0,
    wechat_contact_remark VARCHAR(500) NULL,
    customer_visit_count INT NOT NULL DEFAULT 0,
    customer_visit_minutes INT NOT NULL DEFAULT 0,
    customer_visit_remark VARCHAR(500) NULL,
    key_service_customers JSON NOT NULL COMMENT '持续或断续超过10分钟的重点服务客户',
    team_work_items JSON NOT NULL COMMENT '经理团队工作列表',
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    submitted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_manager_daily_user_date (user_id, report_date),
    KEY idx_manager_daily_date (report_date),
    CONSTRAINT fk_manager_daily_user FOREIGN KEY (user_id) REFERENCES sys_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='经理日报：工作量、重点服务客户和团队工作';
