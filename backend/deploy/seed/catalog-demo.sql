-- DB-08 catalog demo seed. Pure DML; never add this file to Flyway locations.
-- The loader sets @demo_bucket after enforcing its local-dev safety gate.
SET @demo_bucket = COALESCE(NULLIF(@demo_bucket, ''), 'smart-mall-dev');

START TRANSACTION;

INSERT INTO mall_category
  (id, parent_id, category_code, name, level, path, sort_order, status, version)
VALUES
  (88001001, NULL, 'DEMO_AUDIO', '影音娱乐', 1, '/', 10, 'ENABLED', 0),
  (88001002, NULL, 'DEMO_OFFICE', '办公设备', 1, '/', 20, 'ENABLED', 0),
  (88001003, NULL, 'DEMO_HOME', '智能家居', 1, '/', 30, 'ENABLED', 0),
  (88001004, NULL, 'DEMO_WEAR', '可穿戴', 1, '/', 40, 'ENABLED', 0),
  (88001005, NULL, 'DEMO_KITCHEN', '厨房电器', 1, '/', 50, 'ENABLED', 0),
  (88001006, NULL, 'DEMO_OUTDOOR', '出行户外', 1, '/', 60, 'ENABLED', 0),
  (88001011, 88001001, 'DEMO_AUDIO_HEADPHONE', '耳机', 2, '/88001001/', 10, 'ENABLED', 0),
  (88001012, 88001001, 'DEMO_AUDIO_SPEAKER', '音箱', 2, '/88001001/', 20, 'ENABLED', 0),
  (88001021, 88001002, 'DEMO_OFFICE_KB', '键盘鼠标', 2, '/88001002/', 10, 'ENABLED', 0),
  (88001022, 88001002, 'DEMO_OFFICE_STAND', '支架配件', 2, '/88001002/', 20, 'ENABLED', 0),
  (88001031, 88001003, 'DEMO_HOME_CLIMATE', '温控传感', 2, '/88001003/', 10, 'ENABLED', 0),
  (88001032, 88001003, 'DEMO_HOME_LIGHT', '灯饰香氛', 2, '/88001003/', 20, 'ENABLED', 0)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_brand
  (id, brand_code, name, description, sort_order, status, version)
VALUES
  (88002001, 'DEMO_AURORA', 'Aurora', '演示音频品牌', 10, 'ENABLED', 0),
  (88002002, 'DEMO_KEYFORGE', 'Keyforge', '演示键盘品牌', 20, 'ENABLED', 0),
  (88002003, 'DEMO_NESTLITE', 'NestLite', '演示智能家居品牌', 30, 'ENABLED', 0),
  (88002004, 'DEMO_PULSE', 'Pulse', '演示穿戴品牌', 40, 'ENABLED', 0),
  (88002005, 'DEMO_CHEFONE', 'ChefOne', '演示厨房品牌', 50, 'ENABLED', 0),
  (88002006, 'DEMO_VOYAGE', 'Voyage', '演示出行品牌', 60, 'ENABLED', 0),
  (88002007, 'DEMO_DESKLAB', 'DeskLab', '演示办公配件品牌', 70, 'ENABLED', 0),
  (88002008, 'DEMO_AROMA', 'Aroma', '演示灯饰品牌', 80, 'ENABLED', 0),
  (88002009, 'DEMO_AIRLOOP', 'AirLoop', '演示真无线耳机品牌', 90, 'ENABLED', 0),
  (88002010, 'DEMO_SOUNDDOCK', 'SoundDock', '演示音箱品牌', 100, 'ENABLED', 0),
  (88002011, 'DEMO_MOTIONWAVE', 'MotionWave', '演示运动音频品牌', 110, 'ENABLED', 0)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_attribute
  (id, attribute_code, name, value_type, unit, option_json, status)
VALUES
  (88003001, 'DEMO_VARIANT', '演示款式', 'TEXT', NULL, NULL, 'ENABLED'),
  (88003002, 'DEMO_FEATURE', '核心参数', 'TEXT', NULL, NULL, 'ENABLED')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_category_attribute
  (category_id, attribute_id, required_flag, sku_flag, sort_order)
VALUES
  (88001011, 88003001, 1, 1, 10),
  (88001012, 88003001, 1, 1, 10),
  (88001021, 88003001, 1, 1, 10),
  (88001022, 88003001, 1, 1, 10),
  (88001031, 88003001, 1, 1, 10),
  (88001032, 88003001, 1, 1, 10),
  (88001004, 88003001, 1, 1, 10),
  (88001005, 88003001, 1, 1, 10),
  (88001006, 88003001, 1, 1, 10)
ON DUPLICATE KEY UPDATE category_id = category_id;

INSERT INTO sys_file_object
  (id, bucket, object_key, original_name, content_type, size_bytes, sha256,
   biz_type, status, created_by)
VALUES
  (88030001, @demo_bucket, 'demo/catalog/headphones.jpg', 'headphones.jpg', 'image/jpeg', 34170,
   UNHEX('fddfa204fecd30d78ba7759c56c68319b4305cb78ee63efb46612fe7bc7aeacd'), 'PRODUCT_MEDIA', 'ACTIVE', 1),
  (88030002, @demo_bucket, 'demo/catalog/keyboard.jpg', 'keyboard.jpg', 'image/jpeg', 52286,
   UNHEX('ef84f7b5a8d7842f78748e43941be702abf0797089990a5b562398bbc9373019'), 'PRODUCT_MEDIA', 'ACTIVE', 1),
  (88030003, @demo_bucket, 'demo/catalog/speaker.jpg', 'speaker.jpg', 'image/jpeg', 61819,
   UNHEX('97462622d84af60bcc671d8a4954da42917a38678e69cca39c307ed39df6b4ce'), 'PRODUCT_MEDIA', 'ACTIVE', 1),
  (88030004, @demo_bucket, 'demo/catalog/smartwatch.jpg', 'smartwatch.jpg', 'image/jpeg', 64046,
   UNHEX('4e262af7c81e34ba65d483c9670c9b6a3ecffaebab1b58c31cdb122c9544d82a'), 'PRODUCT_MEDIA', 'ACTIVE', 1),
  (88030005, @demo_bucket, 'demo/catalog/backpack.jpg', 'backpack.jpg', 'image/jpeg', 74710,
   UNHEX('685efebb84050c86967b6f48ed4868a1475f7585e62541b66e9094a635943503'), 'PRODUCT_MEDIA', 'ACTIVE', 1),
  (88030006, @demo_bucket, 'demo/catalog/headphones-silver.jpg', 'headphones-silver.jpg', 'image/jpeg', 33200,
   UNHEX('20f5586e83261ee98fa2b8fe75d96fe13b49f2f4882dd5e7dda988894cca2e65'), 'PRODUCT_MEDIA', 'ACTIVE', 1),
  (88030007, @demo_bucket, 'demo/catalog/lamp.jpg', 'lamp.jpg', 'image/jpeg', 25744,
   UNHEX('0ed090776dda6d1cfc68561f602a7d1f7dee963245444aa6bb089ce9af05975f'), 'PRODUCT_MEDIA', 'ACTIVE', 1),
  (88030008, @demo_bucket, 'demo/catalog/wired-headphones.jpg', 'wired-headphones.jpg', 'image/jpeg', 39471,
   UNHEX('f57765e125a9641f82b7fd2db35e675207d196d0955ce3e9fe964836e6ae95e7'), 'PRODUCT_MEDIA', 'ACTIVE', 1),
  (88030009, @demo_bucket, 'demo/catalog/earbuds.jpg', 'earbuds.jpg', 'image/jpeg', 29301,
   UNHEX('032eccaaeea35007e41c764f2368a5a7729be3c60cc5d528a6856acb9e7bb28e'), 'PRODUCT_MEDIA', 'ACTIVE', 1)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_product
  (id, product_no, category_id, brand_id, title, subtitle, selling_points,
   detail_html, service_policy, status, version, search_version, published_at,
   created_by, updated_by)
VALUES
  (88010001, 'DEMO-SPU-1001', 88001011, 88002001, '智听 Pro 降噪耳机', '40dB 主动降噪，30 小时续航',
   JSON_ARRAY('40dB 主动降噪', '30 小时续航', '多设备快切'), '适合通勤与办公场景，支持通透模式与低延迟模式。', '七天无理由，非质量问题运费由买家承担。', 'ON_SALE', 2, 0, '2026-09-20 08:00:00.000', 1, 1),
  (88010002, 'DEMO-SPU-1002', 88001021, 88002002, '云文档机械键盘 K87', '热插拔轴体，三模连接',
   JSON_ARRAY('热插拔轴体', '三模连接', 'PBT 键帽'), '87 配列机械键盘，适合文档与编程。', '整机一年有限保修。', 'ON_SALE', 2, 0, '2026-09-20 08:10:00.000', 1, 1),
  (88010003, 'DEMO-SPU-1003', 88001031, 88002003, '空气感知温控器', '温湿度双传感，App 场景联动',
   JSON_ARRAY('温湿度双传感', 'App 场景联动', '低功耗'), '壁挂式温控器，支持本地显示与场景联动。', '安装损坏不属于退换范围。', 'ON_SALE', 2, 0, '2026-09-20 08:20:00.000', 1, 1),
  (88010004, 'DEMO-SPU-1004', 88001004, 88002004, '昼夜心率手环 S3', '全天心率，睡眠分期',
   JSON_ARRAY('全天心率', '睡眠分期', '5ATM 防水'), '轻量手环，支持消息提醒与运动模式，不用于医疗诊断。', '主体一年有限保修。', 'ON_SALE', 2, 0, '2026-09-20 08:30:00.000', 1, 1),
  (88010005, 'DEMO-SPU-1005', 88001005, 88002005, '静音破壁料理机', '静音罩，八叶刀头',
   JSON_ARRAY('静音罩', '八叶刀头', '易清洗'), '家用破壁机，附食谱与清洁说明。', '食品接触部件拆封后仅支持质量问题退换。', 'ON_SALE', 2, 0, '2026-09-20 08:40:00.000', 1, 1),
  (88010006, 'DEMO-SPU-1006', 88001006, 88002006, '轻量折叠旅行箱 20寸', '可折叠收纳，静音万向轮',
   JSON_ARRAY('可折叠收纳', '静音万向轮', 'TSA 海关锁'), '登机尺寸旅行箱，附尺寸图与保修条款。', '轮组和拉杆一年有限保修。', 'ON_SALE', 2, 0, '2026-09-20 08:50:00.000', 1, 1),
  (88010007, 'DEMO-SPU-1007', 88001022, 88002007, '桌面显示器支架臂', '气弹簧，承重 9kg',
   JSON_ARRAY('气弹簧', '承重 9kg', '走线收纳'), '单臂显示器支架，适配 VESA 75/100。', '安装痕迹不影响质量问题保修。', 'ON_SALE', 2, 0, '2026-09-20 09:00:00.000', 1, 1),
  (88010008, 'DEMO-SPU-1008', 88001032, 88002008, '智能香薰灯', '暖光可调，定时关闭',
   JSON_ARRAY('暖光可调', '精油托盘', '定时关闭'), '香薰与夜灯一体，仅使用水溶性精油。', '耗材与精油不在退换范围。', 'ON_SALE', 2, 0, '2026-09-20 09:10:00.000', 1, 1),
  (88010009, 'DEMO-SPU-1009', 88001011, 88002001, '经典有线耳机', '已下架示例',
   JSON_ARRAY('已下架，不可购买'), '用于演示下架商品的公开隔离。', '历史订单仍保留售后入口。', 'OFF_SALE', 3, 0, '2026-09-18 09:00:00.000', 1, 1),
  (88010010, 'DEMO-SPU-1010', 88001011, 88002009, '轻盈真无线耳机 Air Mini', '草稿示例',
   JSON_ARRAY('轻量佩戴', '双麦通话'), '草稿商品，用于演示编辑和提交审核。', '尚未发布。', 'DRAFT', 0, 0, NULL, 1, 1),
  (88010011, 'DEMO-SPU-1011', 88001012, 88002010, '桌面蓝牙音箱 Mini', '待审核示例',
   JSON_ARRAY('双单元', 'USB-C 供电'), '待审核商品，用于演示发布门禁。', '尚未发布。', 'PENDING_REVIEW', 1, 0, NULL, 1, 1),
  (88010012, 'DEMO-SPU-1012', 88001011, 88002011, '开放式运动耳机 Move', '开放聆听，稳固佩戴',
   JSON_ARRAY('开放式聆听', 'IPX5 防水', '稳固耳挂'), '适合跑步与通勤的开放式运动耳机。', '主体一年有限保修。', 'ON_SALE', 2, 0, '2026-09-20 09:20:00.000', 1, 1)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_product_attribute
  (id, product_id, attribute_id, value_text, sort_order)
VALUES
  (88011001, 88010001, 88003002, '40mm 动圈 / Bluetooth 5.3', 10),
  (88011002, 88010002, 88003002, '87 键 / 三模连接', 10),
  (88011003, 88010003, 88003002, '温度精度 ±0.3℃', 10),
  (88011004, 88010004, 88003002, '约 10 天续航', 10),
  (88011005, 88010005, 88003002, '1200W / 1.5L', 10),
  (88011006, 88010006, 88003002, '20 寸 / PC+铝框', 10),
  (88011007, 88010007, 88003002, 'VESA 75/100 / 2-9kg', 10),
  (88011008, 88010008, 88003002, '12W / 1、2、4 小时定时', 10),
  (88011009, 88010009, 88003002, '3.5mm 有线连接', 10),
  (88011010, 88010010, 88003002, '单耳 4.2g', 10),
  (88011011, 88010011, 88003002, '双 5W 单元', 10),
  (88011012, 88010012, 88003002, 'IPX5 / 约 8 小时续航', 10)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_sku
  (id, product_id, sku_code, barcode, spec_json, spec_hash, sale_price,
   market_price, weight_grams, status, sort_order, version)
VALUES
  (88020001, 88010001, 'DEMO-ATH-PRO-BK', NULL, '{"88003001":"曜石黑标准版"}', UNHEX(SHA2('{"88003001":"曜石黑标准版"}', 256)), 899.00, 999.00, 280, 'ENABLED', 10, 0),
  (88020002, 88010001, 'DEMO-ATH-PRO-SV', NULL, '{"88003001":"雾银标准版"}', UNHEX(SHA2('{"88003001":"雾银标准版"}', 256)), 899.00, 999.00, 280, 'ENABLED', 20, 0),
  (88020003, 88010001, 'DEMO-ATH-PRO-KIT', NULL, '{"88003001":"曜石黑套装"}', UNHEX(SHA2('{"88003001":"曜石黑套装"}', 256)), 1099.00, 1199.00, 360, 'ENABLED', 30, 0),
  (88020004, 88010002, 'DEMO-KF-K87-TEA', NULL, '{"88003001":"深空灰茶轴"}', UNHEX(SHA2('{"88003001":"深空灰茶轴"}', 256)), 459.00, 499.00, 850, 'ENABLED', 10, 0),
  (88020005, 88010002, 'DEMO-KF-K87-RED', NULL, '{"88003001":"米白红轴"}', UNHEX(SHA2('{"88003001":"米白红轴"}', 256)), 479.00, 519.00, 850, 'ENABLED', 20, 0),
  (88020006, 88010003, 'DEMO-NL-TH-W', NULL, '{"88003001":"白色"}', UNHEX(SHA2('{"88003001":"白色"}', 256)), 329.00, 369.00, 180, 'ENABLED', 10, 0),
  (88020007, 88010003, 'DEMO-NL-TH-G', NULL, '{"88003001":"石墨色"}', UNHEX(SHA2('{"88003001":"石墨色"}', 256)), 349.00, 389.00, 180, 'ENABLED', 20, 0),
  (88020008, 88010004, 'DEMO-PL-S3-BK', NULL, '{"88003001":"黑色表带"}', UNHEX(SHA2('{"88003001":"黑色表带"}', 256)), 599.00, 699.00, 45, 'ENABLED', 10, 0),
  (88020009, 88010004, 'DEMO-PL-S3-BL', NULL, '{"88003001":"蓝色表带"}', UNHEX(SHA2('{"88003001":"蓝色表带"}', 256)), 599.00, 699.00, 45, 'ENABLED', 20, 0),
  (88020010, 88010005, 'DEMO-CO-BL-1', NULL, '{"88003001":"单机"}', UNHEX(SHA2('{"88003001":"单机"}', 256)), 799.00, 899.00, 5200, 'ENABLED', 10, 0),
  (88020011, 88010005, 'DEMO-CO-BL-2', NULL, '{"88003001":"双杯套装"}', UNHEX(SHA2('{"88003001":"双杯套装"}', 256)), 999.00, 1099.00, 6000, 'ENABLED', 20, 0),
  (88020012, 88010006, 'DEMO-VG-20-S', NULL, '{"88003001":"冰川银"}', UNHEX(SHA2('{"88003001":"冰川银"}', 256)), 689.00, 759.00, 3100, 'ENABLED', 10, 0),
  (88020013, 88010006, 'DEMO-VG-20-G', NULL, '{"88003001":"墨绿色"}', UNHEX(SHA2('{"88003001":"墨绿色"}', 256)), 689.00, 759.00, 3100, 'ENABLED', 20, 0),
  (88020014, 88010007, 'DEMO-DL-ARM-C', NULL, '{"88003001":"夹具安装"}', UNHEX(SHA2('{"88003001":"夹具安装"}', 256)), 249.00, 299.00, 2800, 'ENABLED', 10, 0),
  (88020015, 88010007, 'DEMO-DL-ARM-H', NULL, '{"88003001":"穿孔安装"}', UNHEX(SHA2('{"88003001":"穿孔安装"}', 256)), 269.00, 319.00, 2800, 'ENABLED', 20, 0),
  (88020016, 88010008, 'DEMO-AR-LAMP-W', NULL, '{"88003001":"奶油白"}', UNHEX(SHA2('{"88003001":"奶油白"}', 256)), 189.00, 229.00, 720, 'ENABLED', 10, 0),
  (88020017, 88010008, 'DEMO-AR-LAMP-D', NULL, '{"88003001":"深胡桃"}', UNHEX(SHA2('{"88003001":"深胡桃"}', 256)), 199.00, 239.00, 720, 'ENABLED', 20, 0),
  (88020018, 88010009, 'DEMO-WIRED-BK', NULL, '{"88003001":"黑色"}', UNHEX(SHA2('{"88003001":"黑色"}', 256)), 99.00, 129.00, 120, 'ENABLED', 10, 0),
  (88020019, 88010009, 'DEMO-WIRED-WH', NULL, '{"88003001":"白色"}', UNHEX(SHA2('{"88003001":"白色"}', 256)), 99.00, 129.00, 120, 'DISABLED', 20, 0),
  (88020020, 88010010, 'DEMO-AIR-MINI-W', NULL, '{"88003001":"云白"}', UNHEX(SHA2('{"88003001":"云白"}', 256)), 299.00, 349.00, 42, 'ENABLED', 10, 0),
  (88020021, 88010010, 'DEMO-AIR-MINI-B', NULL, '{"88003001":"曜黑"}', UNHEX(SHA2('{"88003001":"曜黑"}', 256)), 299.00, 349.00, 42, 'ENABLED', 20, 0),
  (88020022, 88010011, 'DEMO-SD-MINI-G', NULL, '{"88003001":"石墨灰"}', UNHEX(SHA2('{"88003001":"石墨灰"}', 256)), 239.00, 279.00, 620, 'ENABLED', 10, 0),
  (88020023, 88010011, 'DEMO-SD-MINI-S', NULL, '{"88003001":"沙岩色"}', UNHEX(SHA2('{"88003001":"沙岩色"}', 256)), 239.00, 279.00, 620, 'ENABLED', 20, 0),
  (88020024, 88010012, 'DEMO-MW-MOVE-BK', NULL, '{"88003001":"黑色"}', UNHEX(SHA2('{"88003001":"黑色"}', 256)), 499.00, 559.00, 32, 'ENABLED', 10, 0),
  (88020025, 88010012, 'DEMO-MW-MOVE-BL', NULL, '{"88003001":"蓝色"}', UNHEX(SHA2('{"88003001":"蓝色"}', 256)), 499.00, 559.00, 32, 'ENABLED', 20, 0)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_sku_spec
  (sku_id, attribute_id, option_code, value_text, sort_order)
VALUES
  (88020001, 88003001, NULL, '曜石黑标准版', 10),
  (88020002, 88003001, NULL, '雾银标准版', 10),
  (88020003, 88003001, NULL, '曜石黑套装', 10),
  (88020004, 88003001, NULL, '深空灰茶轴', 10),
  (88020005, 88003001, NULL, '米白红轴', 10),
  (88020006, 88003001, NULL, '白色', 10),
  (88020007, 88003001, NULL, '石墨色', 10),
  (88020008, 88003001, NULL, '黑色表带', 10),
  (88020009, 88003001, NULL, '蓝色表带', 10),
  (88020010, 88003001, NULL, '单机', 10),
  (88020011, 88003001, NULL, '双杯套装', 10),
  (88020012, 88003001, NULL, '冰川银', 10),
  (88020013, 88003001, NULL, '墨绿色', 10),
  (88020014, 88003001, NULL, '夹具安装', 10),
  (88020015, 88003001, NULL, '穿孔安装', 10),
  (88020016, 88003001, NULL, '奶油白', 10),
  (88020017, 88003001, NULL, '深胡桃', 10),
  (88020018, 88003001, NULL, '黑色', 10),
  (88020019, 88003001, NULL, '白色', 10),
  (88020020, 88003001, NULL, '云白', 10),
  (88020021, 88003001, NULL, '曜黑', 10),
  (88020022, 88003001, NULL, '石墨灰', 10),
  (88020023, 88003001, NULL, '沙岩色', 10),
  (88020024, 88003001, NULL, '黑色', 10),
  (88020025, 88003001, NULL, '蓝色', 10)
ON DUPLICATE KEY UPDATE sku_id = sku_id;

INSERT INTO mall_product_media
  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
VALUES
  (88040001, 88010001, 88030001, 'IMAGE', 1, 10, '智听 Pro 降噪耳机主图'),
  (88040002, 88010002, 88030002, 'IMAGE', 1, 10, '云文档机械键盘主图'),
  (88040003, 88010003, 88030003, 'IMAGE', 1, 10, '空气感知温控器主图'),
  (88040004, 88010004, 88030004, 'IMAGE', 1, 10, '昼夜心率手环主图'),
  (88040005, 88010005, 88030003, 'IMAGE', 1, 10, '静音破壁料理机主图'),
  (88040006, 88010006, 88030005, 'IMAGE', 1, 10, '轻量折叠旅行箱主图'),
  (88040007, 88010007, 88030006, 'IMAGE', 1, 10, '桌面显示器支架主图'),
  (88040008, 88010008, 88030007, 'IMAGE', 1, 10, '智能香薰灯主图'),
  (88040009, 88010009, 88030008, 'IMAGE', 1, 10, '经典有线耳机主图'),
  (88040010, 88010010, 88030009, 'IMAGE', 1, 10, '轻盈真无线耳机主图'),
  (88040011, 88010011, 88030003, 'IMAGE', 1, 10, '桌面蓝牙音箱主图'),
  (88040012, 88010012, 88030006, 'IMAGE', 1, 10, '开放式运动耳机主图')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_warehouse
  (id, warehouse_code, name, region_code, address_cipher, status)
VALUES
  (88050001, 'DEMO-WH-SH', '上海演示仓', '310000', NULL, 'ENABLED')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO mall_inventory
  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty, version)
VALUES
  (88060001, 88050001, 88020001, 26, 0, 0),
  (88060002, 88050001, 88020002, 8, 0, 0),
  (88060003, 88050001, 88020003, 0, 0, 0),
  (88060004, 88050001, 88020004, 40, 0, 0),
  (88060005, 88050001, 88020005, 12, 0, 0),
  (88060006, 88050001, 88020006, 55, 0, 0),
  (88060007, 88050001, 88020007, 18, 0, 0),
  (88060008, 88050001, 88020008, 33, 0, 0),
  (88060009, 88050001, 88020009, 9, 0, 0),
  (88060010, 88050001, 88020010, 14, 0, 0),
  (88060011, 88050001, 88020011, 6, 0, 0),
  (88060012, 88050001, 88020012, 21, 0, 0),
  (88060013, 88050001, 88020013, 11, 0, 0),
  (88060014, 88050001, 88020014, 60, 0, 0),
  (88060015, 88050001, 88020015, 28, 0, 0),
  (88060016, 88050001, 88020016, 3, 0, 0),
  (88060017, 88050001, 88020017, 15, 0, 0),
  (88060018, 88050001, 88020018, 20, 0, 0),
  (88060019, 88050001, 88020019, 5, 0, 0),
  (88060020, 88050001, 88020020, 30, 0, 0),
  (88060021, 88050001, 88020021, 22, 0, 0),
  (88060022, 88050001, 88020022, 16, 0, 0),
  (88060023, 88050001, 88020023, 14, 0, 0),
  (88060024, 88050001, 88020024, 25, 0, 0),
  (88060025, 88050001, 88020025, 19, 0, 0)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ops_outbox_event
  (id, event_id, aggregate_type, aggregate_id, aggregate_version, event_type,
   payload_json, status, next_attempt_at, created_at, updated_at)
VALUES
  (88070001, '01K60000000000000000000001', 'PRODUCT', 88010001, 2, 'PRODUCT_UPSERT', JSON_OBJECT('productId', '88010001', 'status', 'ON_SALE', 'targetVersion', 2), 'NEW', '2026-09-20 08:00:00.000', '2026-09-20 08:00:00.000', '2026-09-20 08:00:00.000'),
  (88070002, '01K60000000000000000000002', 'PRODUCT', 88010002, 2, 'PRODUCT_UPSERT', JSON_OBJECT('productId', '88010002', 'status', 'ON_SALE', 'targetVersion', 2), 'NEW', '2026-09-20 08:10:00.000', '2026-09-20 08:10:00.000', '2026-09-20 08:10:00.000'),
  (88070003, '01K60000000000000000000003', 'PRODUCT', 88010003, 2, 'PRODUCT_UPSERT', JSON_OBJECT('productId', '88010003', 'status', 'ON_SALE', 'targetVersion', 2), 'NEW', '2026-09-20 08:20:00.000', '2026-09-20 08:20:00.000', '2026-09-20 08:20:00.000'),
  (88070004, '01K60000000000000000000004', 'PRODUCT', 88010004, 2, 'PRODUCT_UPSERT', JSON_OBJECT('productId', '88010004', 'status', 'ON_SALE', 'targetVersion', 2), 'NEW', '2026-09-20 08:30:00.000', '2026-09-20 08:30:00.000', '2026-09-20 08:30:00.000'),
  (88070005, '01K60000000000000000000005', 'PRODUCT', 88010005, 2, 'PRODUCT_UPSERT', JSON_OBJECT('productId', '88010005', 'status', 'ON_SALE', 'targetVersion', 2), 'NEW', '2026-09-20 08:40:00.000', '2026-09-20 08:40:00.000', '2026-09-20 08:40:00.000'),
  (88070006, '01K60000000000000000000006', 'PRODUCT', 88010006, 2, 'PRODUCT_UPSERT', JSON_OBJECT('productId', '88010006', 'status', 'ON_SALE', 'targetVersion', 2), 'NEW', '2026-09-20 08:50:00.000', '2026-09-20 08:50:00.000', '2026-09-20 08:50:00.000'),
  (88070007, '01K60000000000000000000007', 'PRODUCT', 88010007, 2, 'PRODUCT_UPSERT', JSON_OBJECT('productId', '88010007', 'status', 'ON_SALE', 'targetVersion', 2), 'NEW', '2026-09-20 09:00:00.000', '2026-09-20 09:00:00.000', '2026-09-20 09:00:00.000'),
  (88070008, '01K60000000000000000000008', 'PRODUCT', 88010008, 2, 'PRODUCT_UPSERT', JSON_OBJECT('productId', '88010008', 'status', 'ON_SALE', 'targetVersion', 2), 'NEW', '2026-09-20 09:10:00.000', '2026-09-20 09:10:00.000', '2026-09-20 09:10:00.000'),
  (88070009, '01K60000000000000000000009', 'PRODUCT', 88010009, 3, 'PRODUCT_DELETE', JSON_OBJECT('productId', '88010009', 'status', 'OFF_SALE', 'targetVersion', 3), 'NEW', '2026-09-20 09:15:00.000', '2026-09-20 09:15:00.000', '2026-09-20 09:15:00.000'),
  (88070010, '01K60000000000000000000010', 'PRODUCT', 88010012, 2, 'PRODUCT_UPSERT', JSON_OBJECT('productId', '88010012', 'status', 'ON_SALE', 'targetVersion', 2), 'NEW', '2026-09-20 09:20:00.000', '2026-09-20 09:20:00.000', '2026-09-20 09:20:00.000')
ON DUPLICATE KEY UPDATE id = id;

COMMIT;
