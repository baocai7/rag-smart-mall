interface CacheEntry<T> {
  value: T;
  expireTime: number;
}

interface CacheStats {
  count: number;
  totalSize: number;
  memoryCount: number;
}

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

class RequestCache {
  private cache: Map<string, CacheEntry<unknown>>;
  private pendingRequests: Map<string, Promise<unknown>>;

  constructor() {
    this.cache = new Map();
    this.pendingRequests = new Map();
  }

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
