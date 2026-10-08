-- DB-08 transaction/fulfillment demo seed. Pure DML; never add this file to Flyway locations.
-- This seed is restricted to local development by its loader.
SET @demo_user_id = 88000001;
SET @receiver_cipher = UNHEX('01010101010101010101010101d8a859d99bdc8e920d64f795d0320d578daa186d8007c1a4defc3add');
SET @phone_cipher = UNHEX('01020202020202020202020202f93fbeccce6d441b659d15670d166762e7b40835579b567e26bd36');
SET @detail_cipher = UNHEX('010303030303030303030303037d3d6839d93289a45681692b7f39ecf20d038aaa09e71f519cd5ccb1a8342c49481b8693cd4f');
SET @phone_hash = UNHEX(SHA2('13800000000', 256));

START TRANSACTION;

INSERT INTO sys_user
  (id, username, password_hash, nickname, status)
VALUES
  (@demo_user_id, 'demo_customer',
   '$2b$12$C6UzMDM.H6dfI/f/IKcEe.5G3xVhYOiT6lFu8GPyxM9yUk8s4jj6i',
   '演示消费者', 'ACTIVE')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO sys_user_role (user_id, role_id, assigned_by)
VALUES (@demo_user_id, 1, 1)
ON DUPLICATE KEY UPDATE user_id = user_id;

INSERT INTO sys_user_address
  (id, user_id, receiver_cipher, phone_cipher, phone_hash,
   province_code, city_code, district_code, detail_cipher, address_label, is_default)
VALUES
  (880010001, @demo_user_id, @receiver_cipher, @phone_cipher, @phone_hash,
   '310000', '310100', '310115', @detail_cipher, '家', 1)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_cart (id, user_id, status, version)
VALUES (880020001, @demo_user_id, 'ACTIVE', 0)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_cart_item (id, cart_id, sku_id, quantity, selected, version)
VALUES
  (880020011, 880020001, 88020001, 1, 1, 0),
  (880020012, 880020001, 88020004, 2, 1, 0)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_order
  (id, order_no, user_id, status, subtotal, discount_amount, shipping_fee,
   payable_amount, paid_amount, idempotency_key, request_hash, preview_token_hash,
   source, remark, cancel_reason, paid_at, completed_at, version)
VALUES
  (880030001, 'DEMO-ORDER-001', @demo_user_id, 'PENDING_PAYMENT', 899.00, 0.00, 0.00,
   899.00, 0.00, 'demo-order-key-001', UNHEX(SHA2('demo-order-001', 256)),
   UNHEX(SHA2('demo-preview-001', 256)), 'WEB', '待支付演示', NULL, NULL, NULL, 0),
  (880030002, 'DEMO-ORDER-002', @demo_user_id, 'PAID', 459.00, 0.00, 0.00,
   459.00, 459.00, 'demo-order-key-002', UNHEX(SHA2('demo-order-002', 256)),
   UNHEX(SHA2('demo-preview-002', 256)), 'WEB', '已支付演示', NULL, '2026-10-01 10:00:00.000', NULL, 1),
  (880030003, 'DEMO-ORDER-003', @demo_user_id, 'PICKING', 329.00, 0.00, 0.00,
   329.00, 329.00, 'demo-order-key-003', UNHEX(SHA2('demo-order-003', 256)),
   UNHEX(SHA2('demo-preview-003', 256)), 'WEB', '拣货中演示', NULL, '2026-10-01 11:00:00.000', NULL, 2),
  (880030004, 'DEMO-ORDER-004', @demo_user_id, 'SHIPPED', 599.00, 0.00, 0.00,
   599.00, 599.00, 'demo-order-key-004', UNHEX(SHA2('demo-order-004', 256)),
   UNHEX(SHA2('demo-preview-004', 256)), 'WEB', '运输中演示', NULL, '2026-10-01 12:00:00.000', NULL, 3),
  (880030005, 'DEMO-ORDER-005', @demo_user_id, 'COMPLETED', 799.00, 0.00, 0.00,
   799.00, 799.00, 'demo-order-key-005', UNHEX(SHA2('demo-order-005', 256)),
   UNHEX(SHA2('demo-preview-005', 256)), 'WEB', '已完成演示', NULL, '2026-10-01 13:00:00.000', '2026-10-05 15:00:00.000', 4),
  (880030006, 'DEMO-ORDER-006', @demo_user_id, 'CANCELLED', 479.00, 0.00, 0.00,
   479.00, 0.00, 'demo-order-key-006', UNHEX(SHA2('demo-order-006', 256)),
   UNHEX(SHA2('demo-preview-006', 256)), 'WEB', '已取消演示', '用户主动取消', NULL, NULL, 1)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_order_address
  (id, order_id, receiver_cipher, phone_cipher, phone_hash,
   province_code, city_code, district_code, detail_cipher, snapshot_hash)
VALUES
  (880040001, 880030001, @receiver_cipher, @phone_cipher, @phone_hash, '310000', '310100', '310115', @detail_cipher, UNHEX(SHA2('order-address-001', 256))),
  (880040002, 880030002, @receiver_cipher, @phone_cipher, @phone_hash, '310000', '310100', '310115', @detail_cipher, UNHEX(SHA2('order-address-002', 256))),
  (880040003, 880030003, @receiver_cipher, @phone_cipher, @phone_hash, '310000', '310100', '310115', @detail_cipher, UNHEX(SHA2('order-address-003', 256))),
  (880040004, 880030004, @receiver_cipher, @phone_cipher, @phone_hash, '310000', '310100', '310115', @detail_cipher, UNHEX(SHA2('order-address-004', 256))),
  (880040005, 880030005, @receiver_cipher, @phone_cipher, @phone_hash, '310000', '310100', '310115', @detail_cipher, UNHEX(SHA2('order-address-005', 256))),
  (880040006, 880030006, @receiver_cipher, @phone_cipher, @phone_hash, '310000', '310100', '310115', @detail_cipher, UNHEX(SHA2('order-address-006', 256)))
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_order_item
  (id, order_id, product_id, sku_id, product_no_snapshot, sku_code_snapshot,
   title_snapshot, spec_snapshot, image_object_key_snapshot, unit_price, quantity,
   discount_amount, line_amount, shipped_qty, after_sale_qty)
VALUES
  (880050001, 880030001, 88010001, 88020001, 'DEMO-SPU-1001', 'DEMO-ATH-PRO-BK', '智听 Pro 降噪耳机', JSON_OBJECT('款式', '曜石黑标准版'), 'demo/catalog/headphones.jpg', 899.00, 1, 0.00, 899.00, 0, 0),
  (880050002, 880030002, 88010002, 88020004, 'DEMO-SPU-1002', 'DEMO-KF-K87-TEA', '云文档机械键盘 K87', JSON_OBJECT('款式', '深空灰茶轴'), 'demo/catalog/keyboard.jpg', 459.00, 1, 0.00, 459.00, 0, 0),
  (880050003, 880030003, 88010003, 88020006, 'DEMO-SPU-1003', 'DEMO-NL-TH-W', '空气感知温控器', JSON_OBJECT('款式', '白色'), 'demo/catalog/speaker.jpg', 329.00, 1, 0.00, 329.00, 0, 0),
  (880050004, 880030004, 88010004, 88020008, 'DEMO-SPU-1004', 'DEMO-PL-S3-BK', '昼夜心率手环 S3', JSON_OBJECT('款式', '黑色表带'), 'demo/catalog/smartwatch.jpg', 599.00, 1, 0.00, 599.00, 1, 0),
  (880050005, 880030005, 88010005, 88020010, 'DEMO-SPU-1005', 'DEMO-CO-BL-1', '静音破壁料理机', JSON_OBJECT('款式', '单机'), 'demo/catalog/speaker.jpg', 799.00, 1, 0.00, 799.00, 1, 0),
  (880050006, 880030006, 88010002, 88020005, 'DEMO-SPU-1002', 'DEMO-KF-K87-RED', '云文档机械键盘 K87', JSON_OBJECT('款式', '米白红轴'), 'demo/catalog/keyboard.jpg', 479.00, 1, 0.00, 479.00, 0, 0)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_order_status_log
  (id, order_id, from_status, to_status, actor_user_id, actor_type, accepted, reason, trace_id)
VALUES
  (880060001, 880030001, NULL, 'PENDING_PAYMENT', @demo_user_id, 'USER', 1, 'Demo order created', '01KDMO00000000000000000001'),
  (880060002, 880030002, NULL, 'PAID', @demo_user_id, 'USER', 1, 'Mock payment succeeded', '01KDMO00000000000000000002'),
  (880060003, 880030003, NULL, 'PICKING', NULL, 'SYSTEM', 1, 'Fulfillment picking demo', '01KDMO00000000000000000003'),
  (880060004, 880030004, NULL, 'SHIPPED', NULL, 'SYSTEM', 1, 'Shipment demo', '01KDMO00000000000000000004'),
  (880060005, 880030005, NULL, 'COMPLETED', @demo_user_id, 'USER', 1, 'Receipt confirmed demo', '01KDMO00000000000000000005'),
  (880060006, 880030006, NULL, 'CANCELLED', @demo_user_id, 'USER', 1, 'User cancelled demo', '01KDMO00000000000000000006')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_payment
  (id, payment_no, order_id, method, status, amount, idempotency_key,
   external_txn_no, request_hash, response_code, paid_at)
VALUES
  (880070001, 'DEMO-PAY-001', 880030001, 'MOCK', 'INIT', 899.00, 'demo-pay-key-001', NULL, UNHEX(SHA2('demo-pay-001', 256)), 'MOCK_INIT', NULL),
  (880070002, 'DEMO-PAY-002', 880030002, 'MOCK', 'SUCCESS', 459.00, 'demo-pay-key-002', 'DEMO-TXN-002', UNHEX(SHA2('demo-pay-002', 256)), 'MOCK_SUCCESS', '2026-10-01 10:00:00.000'),
  (880070003, 'DEMO-PAY-003', 880030003, 'MOCK', 'SUCCESS', 329.00, 'demo-pay-key-003', 'DEMO-TXN-003', UNHEX(SHA2('demo-pay-003', 256)), 'MOCK_SUCCESS', '2026-10-01 11:00:00.000'),
  (880070004, 'DEMO-PAY-004', 880030004, 'MOCK', 'SUCCESS', 599.00, 'demo-pay-key-004', 'DEMO-TXN-004', UNHEX(SHA2('demo-pay-004', 256)), 'MOCK_SUCCESS', '2026-10-01 12:00:00.000'),
  (880070005, 'DEMO-PAY-005', 880030005, 'MOCK', 'SUCCESS', 799.00, 'demo-pay-key-005', 'DEMO-TXN-005', UNHEX(SHA2('demo-pay-005', 256)), 'MOCK_SUCCESS', '2026-10-01 13:00:00.000'),
  (880070006, 'DEMO-PAY-006', 880030006, 'MOCK', 'CANCELLED', 479.00, 'demo-pay-key-006', NULL, UNHEX(SHA2('demo-pay-006', 256)), 'MOCK_CANCELLED', NULL)
ON DUPLICATE KEY UPDATE id = id;

UPDATE mall_inventory
SET reserved_qty = 1, version = GREATEST(version, 1)
WHERE id = 88060006;

INSERT INTO mall_inventory_log
  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
   before_reserved, after_reserved, reason, actor_user_id, trace_id)
VALUES
  (880080001, 88050001, 88020006, 880030003, 'RESERVE', 'demo-reserve-003', 0, 1, 55, 55, 0, 1, 'Demo picking reservation', NULL, '01KDMO00000000000000000003')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_shipment
  (id, shipment_no, order_id, warehouse_id, status, carrier_code, carrier_name,
   tracking_no, shipped_at, delivered_at, version)
VALUES
  (880090001, 'DEMO-SHIP-004', 880030004, 88050001, 'SHIPPED', 'SF', '顺丰速运', 'DEMO-TRACK-004', '2026-10-03 09:00:00.000', NULL, 1),
  (880090002, 'DEMO-SHIP-005', 880030005, 88050001, 'DELIVERED', 'JD', '京东物流', 'DEMO-TRACK-005', '2026-10-02 09:00:00.000', '2026-10-05 15:00:00.000', 2)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_shipment_item (shipment_id, order_item_id, quantity)
VALUES (880090001, 880050004, 1), (880090002, 880050005, 1)
ON DUPLICATE KEY UPDATE shipment_id = shipment_id;

INSERT INTO mall_shipment_event
  (id, shipment_id, event_type, event_time, location, description, visible_to_user, source)
VALUES
  (880100001, 880090001, 'CREATED', '2026-10-02 08:00:00.000', '上海演示仓', '发货单已创建', 1, 'MALL'),
  (880100002, 880090001, 'SHIPPED', '2026-10-03 09:00:00.000', '上海演示仓', '包裹已发出', 1, 'MOCK_LOGISTICS'),
  (880100003, 880090001, 'TRANSIT', '2026-10-04 12:00:00.000', '深圳转运中心', '已到达转运中心', 0, 'MOCK_LOGISTICS'),
  (880100004, 880090002, 'CREATED', '2026-10-02 08:00:00.000', '上海演示仓', '发货单已创建', 1, 'MALL'),
  (880100005, 880090002, 'SHIPPED', '2026-10-02 09:00:00.000', '上海演示仓', '包裹已发出', 1, 'MOCK_LOGISTICS'),
  (880100006, 880090002, 'DELIVERED', '2026-10-05 15:00:00.000', '收货地址', '包裹已签收', 1, 'MOCK_LOGISTICS')
ON DUPLICATE KEY UPDATE id = id;

COMMIT;
