/**
 * 浏览器交互与性能辅助工具；均需调用方主动调用，未自动订阅或持续监测。
 */
// 防抖：默认在停止调用 wait 毫秒后执行；immediate=true 只在一轮开始执行，不追加尾调用。
function debounce<TArgs extends unknown[]>(
  func: (...args: TArgs) => void,
  wait: number,
  immediate = false
): (...args: TArgs) => void {
  let timeout: ReturnType<typeof setTimeout> | undefined;
  return function executedFunction(this: unknown, ...args: TArgs) {
    const later = () => {
      timeout = undefined;
      if (!immediate) func.apply(this, args);
    };
    const callNow = immediate && !timeout;
    clearTimeout(timeout);
    timeout = setTimeout(later, wait);
    if (callNow) func.apply(this, args);
  };
}

// 节流：每个 limit 窗口只执行首次调用，不保存窗口内最后一次参数，也无取消方法。
function throttle<TArgs extends unknown[]>(
  func: (...args: TArgs) => void,
  limit: number
): (...args: TArgs) => void {
  let inThrottle: boolean | undefined;
  return function executedFunction(this: unknown, ...args: TArgs) {
    if (!inThrottle) {
      func.apply(this, args);
      inThrottle = true;
      setTimeout(() => inThrottle = false, limit);
    }
  };
}

export const performanceUtils = {
  debounce,
  throttle,

  /** 优先安排浏览器空闲回调；回退仅 setTimeout，不构造 IdleDeadline，也不返回取消句柄。 */
  requestIdle(callback: IdleRequestCallback, timeout = 1000): void {
    if ('requestIdleCallback' in window) {
      window.requestIdleCallback(callback, { timeout });
    } else {
      setTimeout(callback, timeout);
    }
  },

  /** 仅测量 fn 同步返回前的耗时；若返回 Promise 不会等待，且未清理同名 performance 条目。 */
  measurePerformance<T>(name: string, fn: () => T): T {
    if ('performance' in window && 'mark' in performance) {
      performance.mark(`${name}-start`);
      const result = fn();
      performance.mark(`${name}-end`);
      performance.measure(name, `${name}-start`, `${name}-end`);
      const measure = performance.getEntriesByName(name)[0];
      console.log(`${name} took ${measure?.duration.toFixed(2)}ms`);
      return result;
    }
    return fn();
  },

  /** 等待 Image 的 load/error 事件；失败拒绝，无超时或取消，也不处理鉴权头。 */
  async loadImage(src: string): Promise<HTMLImageElement> {
    return new Promise((resolve, reject) => {
      const img = new Image();
      img.onload = () => resolve(img);
      img.onerror = reject;
      img.src = src;
    });
  },

  /** 按 1024 进制展示非负文件大小；单位表只含 B..GB，不做完整输入范围校验。 */
  formatFileSize(bytes: number): string {
    if (bytes === 0) return '0 B';
    const k = 1024;
    const sizes = ['B', 'KB', 'MB', 'GB'];
    const i = Math.floor(Math.log(bytes) / Math.log(k));
    return (bytes / Math.pow(k, i)).toFixed(2) + ' ' + (sizes[i] ?? 'B');
  },

  /** 按浏览器本地时区替换模板各占位符首次出现处；未在此处理无效日期。 */
  formatDate(date: string | number | Date, format = 'YYYY-MM-DD HH:mm:ss'): string {
    const d = new Date(date instanceof Date ? date.getTime() : date);
    const year = String(d.getFullYear());
    const month = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    const hours = String(d.getHours()).padStart(2, '0');
    const minutes = String(d.getMinutes()).padStart(2, '0');
    const seconds = String(d.getSeconds()).padStart(2, '0');

    return format
      .replace('YYYY', year)
      .replace('MM', month)
      .replace('DD', day)
      .replace('HH', hours)
      .replace('mm', minutes)
      .replace('ss', seconds);
  },

  formatDuration(seconds: number): string {
    const hours = Math.floor(seconds / 3600);
    const minutes = Math.floor((seconds % 3600) / 60);
    const secs = seconds % 60;

    if (hours > 0) {
      return `${hours}小时${minutes}分钟${secs}秒`;
    } else if (minutes > 0) {
      return `${minutes}分钟${secs}秒`;
    } else {
      return `${secs}秒`;
    }
  },

  /** 优先 Clipboard API，旧浏览器借助临时文本域；旧分支未检查 execCommand 的布尔结果。 */
  copyToClipboard(text: string): Promise<void> {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      return navigator.clipboard.writeText(text);
    } else {
      const textarea = document.createElement('textarea');
      textarea.value = text;
      textarea.style.position = 'fixed';
      textarea.style.opacity = '0';
      document.body.appendChild(textarea);
      textarea.select();
      try {
        document.execCommand('copy');
        return Promise.resolve();
      } catch (err) {
        return Promise.reject(err);
      } finally {
        document.body.removeChild(textarea);
      }
    }
  },

  /** 通过临时 object URL 触发下载并释放 URL；仅触发浏览器行为，不确认文件已保存。 */
  downloadFile(blob: Blob, filename: string): void {
    const url = window.URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    window.URL.revokeObjectURL(url);
  },

  /** 实际导出 CSV 文本而非 XLSX；表头取首行键，当前只转义含逗号/双引号的字符串。 */
  exportToExcel(data: Record<string, unknown>[], filename = 'export.csv'): void {
    // 简单的CSV导出实现
    if (!data || data.length === 0) return;

    const headers = Object.keys(data[0] ?? {});
    const csvContent = [
      headers.join(','),
      ...data.map(row => headers.map(header => {
        const cell = row[header];
        // 处理包含逗号或引号的单元格
        if (typeof cell === 'string' && (cell.includes(',') || cell.includes('"'))) {
          return `"${cell.replace(/"/g, '""')}"`;
        }
        return cell;
      }).join(','))
    ].join('\n');

    const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
    const link = document.createElement('a');
    const url = URL.createObjectURL(blob);
    link.setAttribute('href', url);
    link.setAttribute('download', filename);
    link.style.visibility = 'hidden';
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
  },

  /** 按 UA 子串先后顺序估计浏览器与系统，可能误判包含兼容标识的 Edge/Android 等，不做能力检测。 */
  getBrowserInfo(): { browser: string; os: string; ua: string } {
    const ua = navigator.userAgent;
    let browser = 'Unknown';
    let os = 'Unknown';

    if (ua.includes('Chrome')) {
      browser = 'Chrome';
    } else if (ua.includes('Firefox')) {
      browser = 'Firefox';
    } else if (ua.includes('Safari')) {
      browser = 'Safari';
    } else if (ua.includes('Edge')) {
      browser = 'Edge';
    }

    if (ua.includes('Windows')) {
      os = 'Windows';
    } else if (ua.includes('Mac')) {
      os = 'macOS';
    } else if (ua.includes('Linux')) {
      os = 'Linux';
    } else if (ua.includes('Android')) {
      os = 'Android';
    } else if (ua.includes('iOS')) {
      os = 'iOS';
    }

    return { browser, os, ua };
  },

  isMobile(): boolean {
    return /Android|webOS|iPhone|iPad|iPod|BlackBerry|IEMobile|Opera Mini/i.test(navigator.userAgent);
  },

  /** 只读取浏览器网络连接标志，不证明业务后端或模型服务可达。 */
  isOnline(): boolean {
    return navigator.onLine;
  },

  /** 读取可选 Network Information API 的估计值；未发起测速，不支持时返回 null。 */
  getNetworkSpeed(): { type?: string; downlink?: number; rtt?: number } | null {
    const nav = navigator as Navigator & {
      connection?: NetworkInformationLike;
      mozConnection?: NetworkInformationLike;
      webkitConnection?: NetworkInformationLike;
    };
    const connection = nav.connection || nav.mozConnection || nav.webkitConnection;
    if (!connection) return null;

    return {
      type: connection.effectiveType,
      downlink: connection.downlink,
      rtt: connection.rtt
    };
  }
};

// 非标准 API 的最小类型描述
interface NetworkInformationLike {
  effectiveType?: string;
  downlink?: number;
  rtt?: number;
}

export default performanceUtils;
