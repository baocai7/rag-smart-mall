interface CacheEntry<T> {
  value: T;
  expireTime: number;
}

interface CacheStats {
  count: number;
  totalSize: number;
  memoryCount: number;
}

/** 带前缀的 localStorage 与内存缓存；TTL 为毫秒，读取时检查到期，未启动定时清理。 */
class CacheManager {
  private prefix: string;
  private memoryCache: Map<string, CacheEntry<unknown>>;
  private defaultTTL: number;

  constructor(prefix = 'app_cache_') {
    this.prefix = prefix;
    this.memoryCache = new Map();
    this.defaultTTL = 30 * 60 * 1000; // 30分钟
  }

  generateKey(key: string): string {
    return `${this.prefix}${key}`;
  }

  /** 持久化失败仍写入内存；内存保存原对象引用，持久化保存 JSON 序列化结果。 */
  set<T>(key: string, value: T, ttl: number = this.defaultTTL): void {
    const cacheKey = this.generateKey(key);
    const expireTime = Date.now() + ttl;

    try {
      localStorage.setItem(cacheKey, JSON.stringify({
        value,
        expireTime
      }));
    } catch (error) {
      console.error('LocalStorage set failed:', error);
    }

    this.memoryCache.set(key, { value, expireTime });
  }

  /** 优先读取未过期的持久化项，再读内存；到期删除，缺失返回 null（与缓存 null 无法区分）。 */
  get<T = unknown>(key: string): T | null {
    const cacheKey = this.generateKey(key);

    try {
      const cached = localStorage.getItem(cacheKey);
      if (cached) {
        const { value, expireTime } = JSON.parse(cached) as CacheEntry<unknown>;
        if (Date.now() < expireTime) {
          return value as T;
        } else {
          this.remove(key);
        }
      }
    } catch (error) {
      console.error('LocalStorage get failed:', error);
    }

    const memoryCached = this.memoryCache.get(key);
    if (memoryCached && Date.now() < memoryCached.expireTime) {
      return memoryCached.value as T;
    } else if (memoryCached) {
      this.memoryCache.delete(key);
    }

    return null;
  }

  remove(key: string): void {
    const cacheKey = this.generateKey(key);

    try {
      localStorage.removeItem(cacheKey);
    } catch (error) {
      console.error('LocalStorage remove failed:', error);
    }

    this.memoryCache.delete(key);
  }

  /** 只清本实例前缀的持久化项与本实例内存，不清整个 localStorage。 */
  clear(): void {
    try {
      Object.keys(localStorage).forEach(key => {
        if (key.startsWith(this.prefix)) {
          localStorage.removeItem(key);
        }
      });
    } catch (error) {
      console.error('LocalStorage clear failed:', error);
    }

    this.memoryCache.clear();
  }

  has(key: string): boolean {
    return this.get(key) !== null;
  }

  /** totalSize 是存储字符串长度估计，不是实际字节数；计数包含尚未清理的过期项。 */
  getStats(): CacheStats {
    let count = 0;
    let totalSize = 0;

    try {
      Object.keys(localStorage).forEach(key => {
        if (key.startsWith(this.prefix)) {
          count++;
          totalSize += localStorage.getItem(key)?.length ?? 0;
        }
      });
    } catch (error) {
      console.error('LocalStorage stats failed:', error);
    }

    return {
      count,
      totalSize,
      memoryCount: this.memoryCache.size
    };
  }

  /** 显式清理到期或损坏的持久化项与到期内存项；调用时执行，不自动调度。 */
  cleanup(): void {
    try {
      Object.keys(localStorage).forEach(key => {
        if (key.startsWith(this.prefix)) {
          try {
            const { expireTime } = JSON.parse(localStorage.getItem(key) ?? 'null') as CacheEntry<unknown>;
            if (Date.now() >= expireTime) {
              localStorage.removeItem(key);
            }
          } catch (error) {
            localStorage.removeItem(key);
          }
        }
      });
    } catch (error) {
      console.error('LocalStorage cleanup failed:', error);
    }

    const now = Date.now();
    for (const [key, value] of this.memoryCache.entries()) {
      if (now >= value.expireTime) {
        this.memoryCache.delete(key);
      }
    }
  }
}

/** 内存请求结果缓存与同 key 在途 Promise 合并；调用方负责使 key 包含用户、参数等隔离维度。 */
class RequestCache {
  // clear/remove 只移除映射，不取消真实请求；在途请求随后完成时仍可能重新写入结果缓存。
  private cache: Map<string, CacheEntry<unknown>>;
  private pendingRequests: Map<string, Promise<unknown>>;

  constructor() {
    this.cache = new Map();
    this.pendingRequests = new Map();
  }

  /** 命中结果直接返回；同 key 请求复用 Promise，成功后起算 TTL，失败不缓存并重新抛出。 */
  async get<T>(key: string, fetchFn: () => Promise<T>, ttl = 5000): Promise<T> {
    const cached = this.cache.get(key);
    if (cached && Date.now() < cached.expireTime) {
      return cached.value as T;
    }

    if (this.pendingRequests.has(key)) {
      return this.pendingRequests.get(key) as Promise<T>;
    }

    const promise = fetchFn().then(result => {
      this.cache.set(key, {
        value: result,
        expireTime: Date.now() + ttl
      });
      this.pendingRequests.delete(key);
      return result;
    }).catch(error => {
      this.pendingRequests.delete(key);
      throw error;
    });

    this.pendingRequests.set(key, promise);
    return promise;
  }

  clear(): void {
    this.cache.clear();
    this.pendingRequests.clear();
  }

  remove(key: string): void {
    this.cache.delete(key);
    this.pendingRequests.delete(key);
  }
}

export const cacheManager = new CacheManager();
export const requestCache = new RequestCache();

export default {
  CacheManager,
  RequestCache,
  cacheManager,
  requestCache
};
