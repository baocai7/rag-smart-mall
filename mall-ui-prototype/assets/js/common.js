/* 智购商城原型 · 公共交互 */
(function () {
  const currentPage = location.pathname.split('/').pop() || 'index.html';
  const pageGroups = {
    store: ['index.html'],
    catalog: ['category.html', 'search.html', 'product.html'],
    assistant: ['assistant.html'],
    orders: ['orders.html', 'order-detail.html', 'after-sale.html', 'pay-result.html'],
    account: ['account.html', 'addresses.html', 'sessions.html', 'privacy.html'],
  };
  const isCurrent = (group) => pageGroups[group].includes(currentPage);
  const headerBar = document.querySelector('.site-header__bar');

  // Keep every customer-facing page on one compact, Apple-like global header.
  if (headerBar && !headerBar.querySelector('.global-nav')) {
    const oldCount = document.querySelector('.icon-btn .dot')?.textContent?.trim() || '3';
    headerBar.innerHTML = `
      <a class="logo" href="index.html" aria-label="智购商店首页"><img class="logo__icon" src="assets/branding/zhigou-selection-loop-v1.svg" alt="" aria-hidden="true" /><span class="logo__word">智购</span></a>
      <nav class="global-nav" id="globalNav" aria-label="全局导航">
        <a${isCurrent('store') ? ' class="active" aria-current="page"' : ''} href="index.html">商店</a>
        <a${isCurrent('catalog') ? ' class="active" aria-current="page"' : ''} href="category.html">影音</a>
        <a href="category.html">办公</a>
        <a href="category.html">智能家居</a>
        <a href="category.html">穿戴</a>
        <a${isCurrent('assistant') ? ' class="active" aria-current="page"' : ''} href="assistant.html">AI 导购</a>
        <a${isCurrent('orders') ? ' class="active" aria-current="page"' : ''} href="orders.html">订单</a>
      </nav>
      <nav class="global-actions" aria-label="快捷操作">
        <a class="nav-icon" href="search.html" aria-label="搜索" title="搜索">
          <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="6.5"/><path d="m16 16 4 4"/></svg>
        </a>
        <a class="nav-icon nav-icon--bag" href="cart.html" aria-label="购物车，${oldCount} 件商品" title="购物车">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6.5 8.5h11l1 12h-13l1-12Z"/><path d="M9 9V6.5a3 3 0 0 1 6 0V9"/></svg><span class="nav-badge">${oldCount}</span>
        </a>
        <a class="nav-icon${isCurrent('account') ? ' active' : ''}" href="account.html" aria-label="个人中心" title="个人中心"${isCurrent('account') ? ' aria-current="page"' : ''}>
          <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="8" r="3.25"/><path d="M5.75 20a6.25 6.25 0 0 1 12.5 0"/></svg>
        </a>
        <button class="global-menu" type="button" aria-label="打开导航菜单" aria-controls="globalNav" aria-expanded="false">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 8h14M5 16h14"/></svg>
        </button>
      </nav>`;
  }

  const globalNav = document.querySelector('.global-nav');
  const menuButton = document.querySelector('.global-menu');
  if (globalNav && !globalNav.id) globalNav.id = 'globalNav';
  if (menuButton) {
    menuButton.setAttribute('aria-controls', globalNav?.id || 'globalNav');
    menuButton.addEventListener('click', function () {
      const open = document.querySelector('.site-header')?.classList.toggle('site-header--open');
      document.documentElement.classList.toggle('nav-open', Boolean(open));
      this.setAttribute('aria-expanded', String(Boolean(open)));
      this.setAttribute('aria-label', open ? '关闭导航菜单' : '打开导航菜单');
      this.querySelector('path')?.setAttribute('d', open ? 'M6 6l12 12M18 6 6 18' : 'M5 8h14M5 16h14');
    });
    document.addEventListener('keydown', function (event) {
      if (event.key !== 'Escape' || !document.querySelector('.site-header--open')) return;
      document.querySelector('.site-header')?.classList.remove('site-header--open');
      document.documentElement.classList.remove('nav-open');
      menuButton.setAttribute('aria-expanded', 'false');
      menuButton.setAttribute('aria-label', '打开导航菜单');
      menuButton.querySelector('path')?.setAttribute('d', 'M5 8h14M5 16h14');
      menuButton.focus();
    });
  }

  document.querySelectorAll('.rail-controls').forEach((controls) => {
    const rail = controls.closest('.wrap')?.querySelector('.store-feature-rail');
    if (!rail) return;
    controls.addEventListener('click', function (event) {
      const button = event.target.closest('[data-rail-step]');
      if (!button) return;
      rail.scrollBy({ left: Number(button.dataset.railStep) * 402, behavior: 'smooth' });
    });
  });

  // Toast
  window.toast = function (text, ok) {
    let el = document.querySelector('.toast');
    if (!el) {
      el = document.createElement('div');
      el.className = 'toast';
      document.body.appendChild(el);
    }
    el.textContent = text;
    el.className = 'toast show' + (ok === false ? '' : ' toast--ok');
    clearTimeout(window.__toastTimer);
    window.__toastTimer = setTimeout(() => el.classList.remove('show'), 2200);
  };

  // 单选 chips（父容器内互斥）
  document.addEventListener('click', function (e) {
    const chip = e.target.closest('.chip[data-group]');
    if (!chip) return;
    chip.parentElement
      .querySelectorAll('.chip[data-group="' + chip.dataset.group + '"]')
      .forEach((c) => c.classList.remove('active'));
    chip.classList.add('active');
  });

  // 数量步进器
  document.addEventListener('click', function (e) {
    const btn = e.target.closest('.qty button');
    if (!btn) return;
    const input = btn.parentElement.querySelector('input');
    let v = parseInt(input.value || '1', 10);
    v += btn.dataset.step === '-' ? -1 : 1;
    input.value = Math.max(1, Math.min(99, v));
    input.dispatchEvent(new Event('change', { bubbles: true }));
  });

  // 加购演示
  document.addEventListener('click', function (e) {
    const add = e.target.closest('.add-cart');
    if (!add) return;
    e.stopPropagation();
    toast('已加入购物车');
    const dot = document.querySelector('.nav-badge, .icon-btn .dot');
    if (dot) dot.textContent = String(parseInt(dot.textContent || '0', 10) + 1);
  });

  // 通用 tabs 切换（data-tab-target）
  document.addEventListener('click', function (e) {
    const tab = e.target.closest('[data-tab-target]');
    if (!tab) return;
    const group = tab.closest('[data-tabs]');
    if (!group) return;
    group.querySelectorAll('[data-tab-target]').forEach((t) => t.classList.remove('active'));
    tab.classList.add('active');
    const target = document.querySelector(tab.dataset.tabTarget);
    if (!target) return;
    target.parentElement.querySelectorAll(':scope > .tab-pane').forEach((p) => (p.hidden = true));
    target.hidden = false;
  });
})();
