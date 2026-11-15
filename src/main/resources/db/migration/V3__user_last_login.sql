-- V3：用户最后登录时间（在线列表展示）+ 状态查询索引
ALTER TABLE sys_user
    ADD COLUMN last_login_at DATETIME DEFAULT NULL COMMENT '最后登录时间' AFTER status;

CREATE INDEX idx_user_status ON sys_user (status);
