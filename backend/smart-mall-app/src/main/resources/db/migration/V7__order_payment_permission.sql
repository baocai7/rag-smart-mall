INSERT INTO sys_permission
  (id, permission_code, permission_name, resource, action, description)
VALUES
  (34, 'order:pay-own', 'Pay own order', 'order', 'execute',
   'Create an idempotent mock-payment attempt for an owned order');

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, 34
FROM sys_role r
WHERE r.role_code IN ('CUSTOMER', 'PLATFORM_ADMIN');
