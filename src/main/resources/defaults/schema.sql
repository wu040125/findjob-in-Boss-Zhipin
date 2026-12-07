CREATE TABLE "ai" (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    introduce TEXT,
    prompt TEXT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE boss_blacklist (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    type VARCHAR(20) NOT NULL,
    value VARCHAR(200) NOT NULL,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE boss_config (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    debugger INTEGER DEFAULT 0,
    wait_time INTEGER DEFAULT 10,
    keywords VARCHAR(500),
    city_code VARCHAR(200),
    industry VARCHAR(200),
    job_type VARCHAR(50),
    experience VARCHAR(50),
    degree VARCHAR(200),
    salary VARCHAR(50),
    scale VARCHAR(200),
    stage VARCHAR(200),
    say_hi TEXT,
    expected_salary_min INTEGER,
    expected_salary_max INTEGER,
    enable_ai INTEGER DEFAULT 1,
    send_img_resume INTEGER DEFAULT 0,
    filter_dead_hr INTEGER DEFAULT 1,
    dead_status VARCHAR(200),
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
, allow_repeat_chat INTEGER NOT NULL DEFAULT 0, repeat_chat_messages TEXT);
CREATE TABLE boss_contact_history (account TEXT NOT NULL,job_id TEXT NOT NULL,hr_id TEXT,outcome TEXT NOT NULL,source TEXT NOT NULL,first_at TEXT NOT NULL,last_at TEXT NOT NULL,PRIMARY KEY(account,job_id));
CREATE TABLE "boss_data" (id INTEGER PRIMARY KEY AUTOINCREMENT, encrypt_id TEXT, encrypt_user_id TEXT, company_name TEXT, job_name TEXT, salary TEXT, location TEXT, experience TEXT, degree TEXT, hr_name TEXT, hr_position TEXT, hr_active_status TEXT, delivery_status TEXT, job_description TEXT, job_url TEXT, recruitment_status TEXT, company_address TEXT, industry TEXT, introduce TEXT, financing_stage TEXT, company_scale TEXT, created_at TEXT, updated_at TEXT, status_reason TEXT NOT NULL DEFAULT '');
CREATE TABLE boss_delivery_ledger (id TEXT PRIMARY KEY, account TEXT NOT NULL, day TEXT NOT NULL, job_id TEXT NOT NULL, status TEXT NOT NULL, created_at TEXT NOT NULL, UNIQUE(account,job_id));
CREATE TABLE boss_external_usage (account TEXT NOT NULL,day TEXT NOT NULL,used INTEGER NOT NULL,PRIMARY KEY(account,day));
CREATE TABLE boss_option (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    type TEXT NOT NULL,  -- 选项类型：city, industry, experience, jobType, salary, degree, scale, stage
    name TEXT NOT NULL,  -- 选项名称
    code TEXT NOT NULL,  -- 选项代码
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
, sort_order INTEGER);
CREATE TABLE boss_search_proof (job_id TEXT PRIMARY KEY,rules TEXT NOT NULL);
CREATE TABLE boss_workflow (id INTEGER PRIMARY KEY CHECK(id=1),mode TEXT NOT NULL,confirmed_rules TEXT NOT NULL);
CREATE TABLE "config" (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    config_key VARCHAR(100) NOT NULL UNIQUE,
    config_value TEXT,
    config_type VARCHAR(50) NOT NULL DEFAULT 'string',
    category VARCHAR(50) NOT NULL DEFAULT 'general',
    description TEXT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE "cookie" (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    platform VARCHAR(50) NOT NULL,
    cookie_value TEXT NOT NULL,
    remark TEXT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE default_page_config_seed (id INTEGER PRIMARY KEY);
CREATE TABLE job51_config (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    keywords VARCHAR(500),
    job_area VARCHAR(200),
    salary VARCHAR(200),
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE job51_data ( job_id            BIGINT PRIMARY KEY, job_title         VARCHAR(200), job_link          VARCHAR(300), job_salary_text   VARCHAR(100), job_area          VARCHAR(100), job_edu_req       VARCHAR(50), job_exp_req       VARCHAR(50), job_publish_time  VARCHAR(50), comp_id           BIGINT, comp_name         VARCHAR(200), comp_industry     VARCHAR(100), comp_scale        VARCHAR(50), hr_id             VARCHAR(64), hr_name           VARCHAR(50), hr_title          VARCHAR(100), delivered         INTEGER DEFAULT 0, create_time       DATETIME, update_time       DATETIME);
CREATE TABLE job51_option ( id INTEGER PRIMARY KEY AUTOINCREMENT, type VARCHAR(50), name VARCHAR(100), code VARCHAR(100), sort_order INTEGER, created_at DATETIME, updated_at DATETIME);
CREATE TABLE "liepin_config" (

  "id" INTEGER PRIMARY KEY AUTOINCREMENT,

  "keywords" VARCHAR(500),

  "city" VARCHAR(200),

  "salary_code" VARCHAR(200),

  "created_at" DATETIME DEFAULT CURRENT_TIMESTAMP,

  "updated_at" DATETIME DEFAULT CURRENT_TIMESTAMP

);
CREATE TABLE liepin_data ( job_id            BIGINT PRIMARY KEY, job_title         VARCHAR(200), job_link          VARCHAR(300), job_salary_text   VARCHAR(100), job_area          VARCHAR(100), job_edu_req       VARCHAR(50), job_exp_req       VARCHAR(50), job_publish_time  VARCHAR(50), comp_id           BIGINT, comp_name         VARCHAR(200), comp_industry     VARCHAR(100), comp_scale        VARCHAR(50), hr_id             VARCHAR(64), hr_name           VARCHAR(50), hr_title          VARCHAR(100), hr_im_id          VARCHAR(64), create_time       DATETIME, update_time       DATETIME, delivered INTEGER DEFAULT 0);
CREATE TABLE liepin_option (id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL, name TEXT NOT NULL, code TEXT NOT NULL, created_at DATETIME DEFAULT CURRENT_TIMESTAMP, updated_at DATETIME DEFAULT CURRENT_TIMESTAMP, sort_order INTEGER);
CREATE TABLE zhilian_config (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    keywords VARCHAR(500),
    city_code VARCHAR(200),
    salary VARCHAR(50),
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE zhilian_data ( id INTEGER PRIMARY KEY AUTOINCREMENT, job_id VARCHAR(64), job_title VARCHAR(200), job_link VARCHAR(300), salary VARCHAR(100), location VARCHAR(100), experience VARCHAR(100), degree VARCHAR(100), company_name VARCHAR(200), delivery_status VARCHAR(20) DEFAULT '未投递', create_time DATETIME, update_time DATETIME);
CREATE TABLE zhilian_option ( id INTEGER PRIMARY KEY AUTOINCREMENT, type VARCHAR(50), name VARCHAR(100), code VARCHAR(100), sort_order INTEGER, created_at DATETIME, updated_at DATETIME);
