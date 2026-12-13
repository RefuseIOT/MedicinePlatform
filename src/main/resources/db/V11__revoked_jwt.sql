-- 仅保存主动退出且尚未到期的 JWT ID。账号级撤销复用 V1 的 sys_user.version。
CREATE TABLE IF NOT EXISTS revoked_jwt (
    token_id   CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'JWT ID',
    expires_at BIGINT NOT NULL COMMENT '令牌到期时间（Unix 秒）',
    PRIMARY KEY (token_id),
    KEY idx_revoked_jwt_expiry (expires_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
