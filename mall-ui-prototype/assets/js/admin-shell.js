/* 智购运营台 · 共享侧边栏（按 IA 方案 §3.3 角色菜单分组） */
(function () {
  const MENU = [
    { group: null, items: [{ href: 'index.html', label: '工作台', id: 'dashboard' }] },
    {
      group: '商品与目录',
      items: [
        { href: 'catalog.html', label: '分类 / 品牌 / 属性', id: 'catalog' },
        { href: 'products.html', label: '商品列表', id: 'products' },
        { href: 'product-edit.html', label: '商品编辑', id: 'product-edit' },
        { href: 'index-sync.html', label: '索引同步', id: 'index-sync' },
      ],
    },
    {
      group: '知识库',
      items: [
        { href: 'knowledge.html', label: '知识来源', id: 'knowledge' },
        { href: 'knowledge-jobs.html', label: '上传解析任务', id: 'knowledge-jobs' },
        { href: 'knowledge-versions.html', label: '版本与回滚', id: 'knowledge-versions' },
      ],
    },
    {
      group: '订单履约',
      items: [
        { href: 'fulfillment.html', label: '待履约队列', id: 'fulfillment' },
        { href: 'shipping.html', label: '发货 / 物流', id: 'shipping' },
        { href: 'inventory.html', label: '库存盘点调整', id: 'inventory' },
        { href: 'exceptions.html', label: '异常订单', id: 'exceptions' },
        { href: 'returns.html', label: '退货入库', id: 'returns' },
      ],
    },
    {
      group: '客服与质量',
      items: [
        { href: 'inbox.html', label: '咨询队列', id: 'inbox' },
        { href: 'takeover.html', label: '会话接管台', id: 'takeover' },
        { href: 'faq.html', label: 'FAQ 管理', id: 'faq' },
        { href: 'feedback.html', label: '反馈标注', id: 'feedback' },
        { href: 'quality.html', label: 'RAG 质量报表', id: 'quality' },
        { href: 'golden-set.html', label: '黄金问题集', id: 'golden-set' },
      ],
    },
    {
      group: '平台治理',
      items: [
        { href: 'users.html', label: '用户与角色', id: 'users' },
        { href: 'settings.html', label: '系统参数', id: 'settings' },
        { href: 'models.html', label: '模型 / Prompt', id: 'models' },
        { href: 'mcp.html', label: 'MCP 工具策略', id: 'mcp' },
        { href: 'health.html', label: '健康与任务', id: 'health' },
        { href: 'audit.html', label: '审计日志', id: 'audit' },
        { href: 'analytics.html', label: '搜索分析', id: 'analytics' },
      ],
    },
  ];

  const current = location.pathname.split('/').pop() || 'index.html';
  const host = document.getElementById('adminSide');
  if (!host) return;

  let html =
    '<a class="logo" href="index.html"><span class="logo__mark">智</span><span>运营台<small>ADMIN</small></span></a><nav>';
  for (const section of MENU) {
    if (section.group) html += `<p class="nav-group">${section.group}</p>`;
    for (const item of section.items) {
      const active = item.href === current ? ' class="active"' : '';
      html += `<a href="${item.href}"${active}>${item.label}</a>`;
    }
  }
  html += '</nav>';
  host.innerHTML = html;
})();
