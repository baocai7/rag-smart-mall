/**
 * 图标库静态数据与检索工具
 * 提供按分类组织的 Iconify 图标列表，以及全量去重获取、关键词搜索辅助函数
 */

/** 图标分类数据结构 */
export interface IconCategory {
  /** 分类显示名称 */
  name: string
  /** 该分类下的图标名称列表 */
  icons: string[]
}

/** 单个图标条目数据结构 */
export interface IconItem {
  /** 图标名称（如 mdi:home） */
  name: string
  /** 所属分类名称 */
  category: string
}

/** 预置图标分类清单（涵盖 Material Design Icons、Heroicons、Lucide、Carbon） */
export const iconCategories: IconCategory[] = [
  {
    name: '基础',
    icons: [
      'mdi:home', 'mdi:home-outline', 'mdi:account', 'mdi:account-outline',
      'mdi:cog', 'mdi:cog-outline', 'mdi:bell', 'mdi:bell-outline',
      'mdi:email', 'mdi:email-outline', 'mdi:phone', 'mdi:phone-outline',
      'mdi:calendar', 'mdi:calendar-outline', 'mdi:clock', 'mdi:clock-outline',
      'mdi:heart', 'mdi:heart-outline', 'mdi:star', 'mdi:star-outline',
      'mdi:magnify', 'mdi:close', 'mdi:plus', 'mdi:minus',
      'mdi:check', 'mdi:menu', 'mdi:dots-vertical', 'mdi:dots-horizontal',
      'mdi:check-circle', 'mdi:check-circle-outline', 'mdi:close-circle', 'mdi:close-circle-outline',
      'mdi:information', 'mdi:information-outline', 'mdi:help-circle', 'mdi:help-circle-outline',
      'mdi:alert-circle', 'mdi:alert-circle-outline', 'mdi:history', 'mdi:history'
    ]
  },
  {
    name: '导航',
    icons: [
      'mdi:chevron-left', 'mdi:chevron-right', 'mdi:chevron-up', 'mdi:chevron-down',
      'mdi:arrow-left', 'mdi:arrow-right', 'mdi:arrow-up', 'mdi:arrow-down',
      'mdi:menu-open', 'mdi:menu-close', 'mdi:backburger',
      'mdi:logout', 'mdi:login', 'mdi:exit-to-app',
      'mdi:refresh', 'mdi:reload', 'mdi:sync',
      'mdi:arrow-left-circle', 'mdi:arrow-right-circle', 'mdi:arrow-up-circle', 'mdi:arrow-down-circle',
      'mdi:arrow-left-bold', 'mdi:arrow-right-bold', 'mdi:arrow-up-bold', 'mdi:arrow-down-bold',
      'mdi:compass', 'mdi:compass-outline', 'mdi:map-marker', 'mdi:map-marker-outline'
    ]
  },
  {
    name: '文档文件',
    icons: [
      'mdi:file', 'mdi:file-outline', 'mdi:file-document', 'mdi:file-document-outline',
      'mdi:file-pdf', 'mdi:file-excel', 'mdi:file-word', 'mdi:file-image',
      'mdi:folder', 'mdi:folder-outline', 'mdi:folder-open', 'mdi:folder-open-outline',
      'mdi:folder-plus', 'mdi:file-plus', 'mdi:file-upload', 'mdi:file-download',
      'mdi:cloud-upload', 'mdi:cloud-download',
      'mdi:file-code', 'mdi:file-code-outline', 'mdi:file-music', 'mdi:file-video',
      'mdi:file-hidden', 'mdi:file-export', 'mdi:file-import', 'mdi:file-find',
      'mdi:folder-lock', 'mdi:folder-lock-open', 'mdi:folder-search', 'mdi:folder-sync'
    ]
  },
  {
    name: '编辑操作',
    icons: [
      'mdi:pencil', 'mdi:pencil-outline', 'mdi:delete', 'mdi:delete-outline',
      'mdi:content-copy', 'mdi:content-cut', 'mdi:content-paste', 'mdi:content-save',
      'mdi:undo', 'mdi:redo', 'mdi:undo-variant', 'mdi:redo-variant',
      'mdi:eye', 'mdi:eye-outline', 'mdi:eye-off', 'mdi:eye-off-outline',
      'mdi:lock', 'mdi:lock-outline', 'mdi:lock-open', 'mdi:lock-open-outline',
      'mdi:filter', 'mdi:filter-outline', 'mdi:sort', 'mdi:sort-ascending', 'mdi:sort-descending',
      'mdi:format-bold', 'mdi:format-italic', 'mdi:format-underline', 'mdi:format-strikethrough',
      'mdi:format-align-left', 'mdi:format-align-center', 'mdi:format-align-right', 'mdi:format-align-justify',
      'mdi:format-list-bulleted', 'mdi:format-list-numbered', 'mdi:link', 'mdi:link-off'
    ]
  },
  {
    name: '用户权限',
    icons: [
      'mdi:account-group', 'mdi:account-multiple', 'mdi:account-supervisor',
      'mdi:account-key', 'mdi:account-lock', 'mdi:account-check',
      'mdi:shield', 'mdi:shield-outline', 'mdi:shield-account', 'mdi:shield-check',
      'mdi:security', 'mdi:key', 'mdi:key-outline', 'mdi:key-variant',
      'mdi:badge-account', 'mdi:card-account-details',
      'mdi:account-plus', 'mdi:account-minus', 'mdi:account-edit', 'mdi:account-remove',
      'mdi:account-cog', 'mdi:account-details', 'mdi:account-search', 'mdi:account-star',
      'mdi:shield-lock', 'mdi:shield-key', 'mdi:shield-plus', 'mdi:shield-remove'
    ]
  },
  {
    name: '仪表数据',
    icons: [
      'mdi:view-dashboard', 'mdi:view-dashboard-outline',
      'mdi:chart-bar', 'mdi:chart-line', 'mdi:chart-pie', 'mdi:chart-donut',
      'mdi:chart-box', 'mdi:chart-box-outline', 'mdi:chart-timeline',
      'mdi:monitor-dashboard', 'mdi:gauge', 'mdi:signal', 'mdi:signal-cellular-3',
      'mdi:trending-up', 'mdi:trending-down', 'mdi:poll', 'mdi:finance',
      'mdi:chart-arc', 'mdi:chart-areaspline', 'mdi:chart-bell-curve', 'mdi:chart-bubble',
      'mdi:chart-gantt', 'mdi:chart-histogram', 'mdi:chart-multiline', 'mdi:chart-scatter-plot',
      'mdi:table', 'mdi:table-large', 'mdi:table-edit', 'mdi:table-search'
    ]
  },
  {
    name: '设置工具',
    icons: [
      'mdi:cog', 'mdi:cog-outline', 'mdi:wrench', 'mdi:wrench-outline',
      'mdi:tune', 'mdi:tune-vertical', 'mdi:hammer-wrench',
      'mdi:palette', 'mdi:palette-outline', 'mdi:palette-swatch',
      'mdi:theme-light-dark', 'mdi:brightness-6', 'mdi:invert-colors',
      'mdi:tools', 'mdi:toolbox', 'mdi:toolbox-outline',
      'mdi:screwdriver', 'mdi:spanner', 'mdi:hammer', 'mdi:pliers',
      'mdi:brush', 'mdi:brush-variant', 'mdi:format-paint', 'mdi:eyedropper',
      'mdi:printer', 'mdi:printer-outline', 'mdi:scanner', 'mdi:usb'
    ]
  },
  {
    name: '通知消息',
    icons: [
      'mdi:bell', 'mdi:bell-outline', 'mdi:bell-ring', 'mdi:bell-ring-outline',
      'mdi:message', 'mdi:message-outline', 'mdi:message-text', 'mdi:message-text-outline',
      'mdi:forum', 'mdi:forum-outline', 'mdi:comment', 'mdi:comment-outline',
      'mdi:alert', 'mdi:alert-outline', 'mdi:alert-circle', 'mdi:alert-circle-outline',
      'mdi:information', 'mdi:information-outline',
      'mdi:help-circle', 'mdi:help-circle-outline',
      'mdi:bell-plus', 'mdi:bell-minus', 'mdi:bell-remove', 'mdi:bell-check',
      'mdi:message-plus', 'mdi:message-minus', 'mdi:message-alert', 'mdi:message-check',
      'mdi:comment-plus', 'mdi:comment-minus', 'mdi:comment-alert', 'mdi:comment-check'
    ]
  },
  {
    name: '媒体多媒体',
    icons: [
      'mdi:image', 'mdi:image-outline', 'mdi:image-multiple',
      'mdi:camera', 'mdi:video', 'mdi:play', 'mdi:play-circle-outline',
      'mdi:music', 'mdi:music-note', 'mdi:headphones',
      'mdi:microphone', 'mdi:volume-high', 'mdi:volume-off',
      'mdi:image-plus', 'mdi:image-minus', 'mdi:image-search', 'mdi:image-edit',
      'mdi:camera-outline', 'mdi:camera-plus', 'mdi:video-outline', 'mdi:video-plus',
      'mdi:pause', 'mdi:pause-circle-outline', 'mdi:stop', 'mdi:stop-circle-outline',
      'mdi:skip-next', 'mdi:skip-previous', 'mdi:fast-forward', 'mdi:rewind'
    ]
  },
  {
    name: '电商购物',
    icons: [
      'mdi:cart', 'mdi:cart-outline', 'mdi:shopping', 'mdi:shopping-outline',
      'mdi:basket', 'mdi:basket-outline', 'mdi:store', 'mdi:store-outline',
      'mdi:wallet', 'mdi:wallet-outline', 'mdi:cash', 'mdi:credit-card',
      'mdi:tag', 'mdi:tag-outline', 'mdi:tag-multiple',
      'mdi:ticket', 'mdi:ticket-outline', 'mdi:gift', 'mdi:gift-outline',
      'mdi:cart-plus', 'mdi:cart-minus', 'mdi:cart-remove', 'mdi:cart-check',
      'mdi:cash-multiple', 'mdi:cash-register', 'mdi:coin', 'mdi:currency-usd',
      'mdi:sale', 'mdi:barcode', 'mdi:receipt', 'mdi:storefront'
    ]
  },
  {
    name: '设备数码',
    icons: [
      'mdi:cellphone', 'mdi:cellphone-link', 'mdi:tablet', 'mdi:tablet-dashboard',
      'mdi:laptop', 'mdi:desktop-mac', 'mdi:desktop-classic', 'mdi:monitor',
      'mdi:television', 'mdi:television-classic', 'mdi:watch', 'mdi:watch-variant',
      'mdi:router-wireless', 'mdi:mouse', 'mdi:keyboard', 'mdi:printer',
      'mdi:headphones-bluetooth', 'mdi:speaker', 'mdi:speaker-wireless', 'mdi:gamepad-variant'
    ]
  },
  {
    name: '开发编程',
    icons: [
      'mdi:code-tags', 'mdi:code-braces', 'mdi:code-brackets', 'mdi:code-parentheses',
      'mdi:github', 'mdi:gitlab', 'mdi:bitbucket', 'mdi:git',
      'mdi:language-javascript', 'mdi:language-typescript', 'mdi:language-python', 'mdi:language-java',
      'mdi:language-html5', 'mdi:language-css3', 'mdi:vuejs', 'mdi:react',
      'mdi:angular', 'mdi:nodejs', 'mdi:docker', 'mdi:aws',
      'mdi:database', 'mdi:database-search', 'mdi:server', 'mdi:server-network',
      'mdi:api', 'mdi:web', 'mdi:webhook', 'mdi:cloud'
    ]
  },
  {
    name: 'Heroicons',
    icons: [
      'heroicons:academic-cap', 'heroicons:archive-box', 'heroicons:book-open',
      'heroicons:briefcase', 'heroicons:building-office', 'heroicons:clipboard',
      'heroicons:cloud', 'heroicons:code-bracket', 'heroicons:cursor-arrow-rays',
      'heroicons:globe-alt', 'heroicons:light-bulb', 'heroicons:link',
      'heroicons:map', 'heroicons:newspaper', 'heroicons:puzzle-piece',
      'heroicons:rocket-launch', 'heroicons:sparkles', 'heroicons:user-group',
      'heroicons:adjustments-horizontal', 'heroicons:arrow-trending-up', 'heroicons:beaker',
      'heroicons:bell-alert', 'heroicons:bolt', 'heroicons:bug-ant',
      'heroicons:calculator', 'heroicons:calendar-days', 'heroicons:camera',
      'heroicons:chart-bar-square', 'heroicons:chart-pie', 'heroicons:chat-bubble-left-right',
      'heroicons:check-badge', 'heroicons:circle-stack', 'heroicons:clock',
      'heroicons:command-line', 'heroicons:computer-desktop', 'heroicons:cpu-chip',
      'heroicons:credit-card', 'heroicons:cube', 'heroicons:currency-dollar',
      'heroicons:document-text', 'heroicons:envelope', 'heroicons:exclamation-triangle',
      'heroicons:eye-dropper', 'heroicons:face-smile', 'heroicons:film',
      'heroicons:finger-print', 'heroicons:fire', 'heroicons:flag'
    ]
  },
  {
    name: 'Lucide',
    icons: [
      'lucide:activity', 'lucide:airplay', 'lucide:album', 'lucide:aperture',
      'lucide:atom', 'lucide:award', 'lucide:ban', 'lucide:binary',
      'lucide:bot', 'lucide:box', 'lucide:brain', 'lucide:bug',
      'lucide:database', 'lucide:flame', 'lucide:gem', 'lucide:git-branch',
      'lucide:globe', 'lucide:layers', 'lucide:life-buoy', 'lucide:package',
      'lucide:anchor', 'lucide:archive', 'lucide:axe', 'lucide:backpack',
      'lucide:badge', 'lucide:baggage-claim', 'lucide:banknote', 'lucide:bar-chart-3',
      'lucide:battery', 'lucide:beaker', 'lucide:bell-ring', 'lucide:bike',
      'lucide:bird', 'lucide:blocks', 'lucide:bluetooth', 'lucide:bomb',
      'lucide:bone', 'lucide:book-marked', 'lucide:bookmark-plus', 'lucide:boom-box',
      'lucide:briefcase', 'lucide:brush', 'lucide:building-2', 'lucide:bus',
      'lucide:cable', 'lucide:calculator', 'lucide:calendar-clock', 'lucide:camera'
    ]
  },
  {
    name: 'Carbon',
    icons: [
      'carbon:application', 'carbon:apps', 'carbon:blog', 'carbon:bookmark',
      'carbon:catalog', 'carbon:chat', 'carbon:collaborate', 'carbon:compare',
      'carbon:connect', 'carbon:deploy', 'carbon:development', 'carbon:document',
      'carbon:earth', 'carbon:event', 'carbon:explore', 'carbon:export',
      'carbon:growth', 'carbon:idea', 'carbon:improve-relevance', 'carbon:launch',
      'carbon:activity', 'carbon:alarm', 'carbon:analytics', 'carbon:api',
      'carbon:archive', 'carbon:assembly-cluster', 'carbon:asset', 'carbon:attachment',
      'carbon:audio-console', 'carbon:awash-color', 'carbon:badge', 'carbon:bar',
      'carbon:battery-full', 'carbon:bics-smart-alert', 'carbon:blockchain', 'carbon:bluetooth',
      'carbon:book', 'carbon:box', 'carbon:branch', 'carbon:building',
      'carbon:bullhorn', 'carbon:bus', 'carbon:button', 'carbon:cad',
      'carbon:cafe', 'carbon:calculator', 'carbon:calendar', 'carbon:camera'
    ]
  }
]

/**
 * 获取所有分类下的去重图标列表
 * 按分类顺序遍历并利用 Set 去重，保留图标首次出现时所属的分类名
 *
 * @returns 去重后的图标条目数组
 */
export function getAllIcons(): IconItem[] {
  const set = new Set<string>()
  const result: IconItem[] = []
  iconCategories.forEach(cat => {
    cat.icons.forEach(icon => {
      if (!set.has(icon)) {
        set.add(icon)
        result.push({ name: icon, category: cat.name })
      }
    })
  })
  return result
}

/**
 * 按关键词模糊搜索图标名称（忽略大小写）
 * 若查询词为空或仅含空白字符，则返回全部去重图标
 *
 * @param query 搜索关键词
 * @returns 匹配的图标条目数组
 */
export function searchIcons(query: string): IconItem[] {
  if (!query || !query.trim()) return getAllIcons()
  const q = query.toLowerCase().trim()
  return getAllIcons().filter(i => i.name.toLowerCase().includes(q))
}
