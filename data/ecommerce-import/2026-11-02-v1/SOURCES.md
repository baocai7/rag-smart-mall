# 来源决策与归属

调查与获取日期：2026-11-02。只访问公开资料、开放文件及只读源信息。未登录电商平台，未使用付费账号、Cookie 或密钥。以下区分实际交付数量和上游声称的数据规模。

| 来源 | 字段与限制 | 决定 |
|---|---|---|
| 维基百科条目固定版本 | 中国大陆地区实际发行型号、部分精确配置和历史人民币定价；二手资料，不是店铺行情 | 交付 36 个型号。仅选能辨认地区及日期的记录；不复制照片、营销文案或大段正文。起价与配置价分开 |
| [香港消委会网上价格一览通](https://data.gov.hk/en-data/dataset/cc-pricewatch-pricewatch) · [原始 JSON](https://online-price-watch.consumer.org.hk/opw/opendata/pricewatch.json) · [数据字典](https://online-price-watch.consumer.org.hk/opw/opendata/pricewatch_data_dictionary.pdf) | 官方开放数据记录各连锁商户网上单件价及优惠；按日更新，地区是香港 | 交付完整单次快照。时间取实际响应头，文件 SHA 见清单；港币保留原币种。可按授权来源独立更新 |
| [国家信息中心：电商商品及网店数据，北大开放研究数据平台 V1](https://doi.org/10.18170/DVN/QJAFTE) | 京东、淘宝，2017-10-17 至 10-22；元数据称 703,500 条，条款标 CC0，说明主数据文件要求注册登录 | 0 条入包。适合扩大大陆历史覆盖；须由具备合法访问权的人员取得并核实文件用途，先去除不需要的店铺联系人等字段。不能当成在售商品 |
| [淘宝客商品详情](https://developer.alibaba.com/docs/api.htm?apiId=46283) · [场景权限说明](https://developer.alibaba.com/docs/doc.htm?articleId=118419&docType=1&treeId=687) | 此文档的“不需要授权”指可不传用户 session；仍要求应用 AppKey、签名与相应场景权限 | 0 条。近期大陆价优先由有权商家导出；若走接口，需先明确应用权限、价格字段的券/补贴条件、缓存期限和展示/再分发许可 |
| [京东平台入口与迁移公告](https://jos.jd.com/faq/list.htm?id=847) · [工品通价格接口](https://opendoc.jd.com/iopv2/iopv2/价格/查询商品售卖价.html) · [企业采购 VOP 服务协议](https://vop.jd.com/reg/agreement) | 商家、联盟、工品通、企业采购为不同业务。工品通查询客户商品池且须 token；VOP 协议只适用于 VOP，非全站商品开放许可 | 0 条。按业务申请对应权限，客户协议价不能代表消费者市场价。既不使用非公开接口，也不以第三方代抓代替许可 |
| [京东产品溢价研究 V1，Mendeley](https://data.mendeley.com/datasets/j6ztzt9bsj/1) | 发布者说明来自京东，CC BY 4.0。未成功取得文件清单，实际字段、采样时间、商品身份和文件内容尚未核验 | 0 条。列为大陆学术来源候选；不把论文发布时间当成采价日 |
| [Open Food Facts 数据许可与接入说明](https://openfoodfacts.github.io/openfoodfacts-server/api/) · [Wikidata 数据访问](https://www.wikidata.org/wiki/Wikidata:Data_access) | 前者数据库 ODbL、单项内容另有许可，销售国标签不能证明大陆网店报价；后者结构化数据 CC0，部分条目是整个型号系列 | 未合并。可作品牌、条码或型号辅助匹配；抽查的小米14实体不是可售 SKU |
| [Apple 中国站条款](https://www.apple.com.cn/legal/internet-services/terms/site.html) · [OPPO 官网条款](https://www.oppo.com/cn/terms/) | 官网可读并不授予批量采集/再发布权。大疆商店中国路径在本次核对还出现了海外站点重定向 | 厂商商城页面、海外商店价及搜索缓存价均未纳入。OPPO 型号仅来自下方开放许可条目 |

**大陆派生数据的归属。** 来源为下列维基百科条目的贡献者，可在链接所对应的条目历史中查看作者。基于条目中的标识、金额、日期重新选取和编排，统一简体名称、配置表示、当地币种和日期，不含图片。大陆摘录及其派生目录/价格文件按 [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) 提供；分发派生材料请保留来源、改编说明和同一许可。[维基媒体使用条款 §7](https://foundation.wikimedia.org/wiki/Policy:Terms_of_Use#7._Licensing_of_Content)。品牌名用于识别商品，不表示品牌授权、经销关系或背书。

| 固定来源（含历史入口） | 本包取值定位 |
|---|---|
| [小米手机产品列表 · 95275503](https://zh.wikipedia.org/w/index.php?oldid=95275503) | 国内数字系列的版本与售价；该表明确标价是发售时的人民币价（特殊注明除外）。排除国际机型 |
| [小米平板 · 94428566](https://zh.wikipedia.org/w/index.php?oldid=94428566) | 型号行及配置栏；柔光版和标准版分开 |
| [红米产品列表 · 95304518](https://zh.wikipedia.org/w/index.php?oldid=95304518) | 红米 Note 4 特供和 Note 4X 超值两行；京东渠道依据表内关联参考资料，仅指当年 |
| [OPPO Find X7 · 93611285](https://zh.wikipedia.org/w/index.php?oldid=93611285) | 大陆定价表；容量原文疑似笔误的 1TB 行未用 |
| [华为 Mate 80 系列 · 92381280](https://zh.wikipedia.org/w/index.php?oldid=92381280) | 大陆型号起价；不使用香港价格 |
| [华为手表 · 94265428](https://zh.wikipedia.org/w/index.php?oldid=94265428) | 国行首发价及表带款，不使用欧元 |
| [Tmall Genie · 1335981286](https://en.wikipedia.org/w/index.php?oldid=1335981286) | 初代中国上市时间与 introductory price |
| [小米空气净化器 · 87663125](https://zh.wikipedia.org/w/index.php?oldid=87663125) | 初代和第二代定价；第二代只记录到月 |
| [小米盒子 · 87663131](https://zh.wikipedia.org/w/index.php?oldid=87663131) | 第三代开售日期和价格 |

**香港快照归属。** 香港特别行政区政府 DATA.GOV.HK 提供开放数据入口；此数据集的知识产权拥有人为香港消费者委员会。[DATA.GOV.HK 使用条款](https://data.gov.hk/en/terms-and-conditions)列明复用和署名条件。这套数据单独保存，不将维基百科许可套用到它。原始 gzip 副本随本说明提供；如另行分发相应副本，请附本段及资源链接。规范化文件每行均带来源和归属。源文件中的三个语言版本只在原始文件保留；派生数据取简体中文、按字段做全半角和空白规整、把优惠与同一商户关联，不改变价格。
