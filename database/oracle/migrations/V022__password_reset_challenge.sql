CREATE TABLE password_reset_challenge (
    app_user_id NUMBER(19) NOT NULL,
    code_hash   VARCHAR2(255 CHAR) NOT NULL,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    attempts    NUMBER(2) DEFAULT 0 NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_password_reset_challenge PRIMARY KEY (app_user_id),
    CONSTRAINT fk_password_reset_user FOREIGN KEY (app_user_id) REFERENCES app_user (app_user_id),
    CONSTRAINT ck_password_reset_attempts CHECK (attempts BETWEEN 0 AND 5)
);
