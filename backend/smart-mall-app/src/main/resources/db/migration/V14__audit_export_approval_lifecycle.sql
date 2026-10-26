ALTER TABLE ops_maintenance_job
  ADD COLUMN approved_by BIGINT UNSIGNED NULL AFTER requested_by,
  ADD COLUMN approved_at DATETIME(3) NULL AFTER approved_by,
  ADD COLUMN rejection_reason VARCHAR(500) NULL AFTER approved_at,
  ADD COLUMN result_expires_at DATETIME(3) NULL AFTER result_file_id,
  ADD COLUMN downloaded_at DATETIME(3) NULL AFTER result_expires_at;
ALTER TABLE ops_maintenance_job
  ADD COLUMN worker_token VARCHAR(64) NULL AFTER downloaded_at;

ALTER TABLE ops_maintenance_job
  DROP CHECK ck_ops_maintenance_job_status;

ALTER TABLE ops_maintenance_job
  ADD CONSTRAINT ck_ops_maintenance_job_status CHECK
    (status IN ('PENDING', 'APPROVED', 'REJECTED', 'RUNNING', 'SUCCEEDED', 'FAILED', 'CANCELLED', 'EXPIRED'));

ALTER TABLE ops_maintenance_job
  ADD CONSTRAINT fk_ops_maintenance_job_approver FOREIGN KEY (approved_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT;

INSERT INTO sys_permission (id, permission_code, permission_name, resource, action, description)
VALUES (35, 'audit:export', 'Approve and download audit exports', 'audit', 'export', NULL);

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p ON p.permission_code = 'audit:export'
WHERE r.role_code = 'PLATFORM_ADMIN';
