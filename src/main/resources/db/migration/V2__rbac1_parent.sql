-- V2：RBAC1 角色继承（单继承邻接表）
ALTER TABLE sys_role
    ADD COLUMN parent_id BIGINT NULL COMMENT '父角色，NULL 为根' AFTER id;

CREATE INDEX idx_role_parent ON sys_role (parent_id);
