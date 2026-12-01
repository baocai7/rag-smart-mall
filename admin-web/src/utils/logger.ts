type LogLevel = 'INFO' | 'WARN' | 'ERROR' | 'DEBUG';

interface LogEntry {
  timestamp: string;
  level: LogLevel;
  message: string;
  data: unknown;
}

interface ErrorLike {
  message?: string;
  stack?: string;
  name?: string;
}

/** 当前页面内存日志，最多保留 1000 条；不持久化、不上传，传入 data 不会自动脱敏。 */
class Logger {
  private logs: LogEntry[] = [];
  private maxLogs = 1000;
  private isDevelopment: boolean = import.meta.env.DEV;

  /** 记录 ISO 时间戳并按容量淘汰最旧项；仅开发环境同步输出 console。 */
  log(level: LogLevel, message: string, data: unknown = null): void {
    const timestamp = new Date().toISOString();
    const logEntry: LogEntry = {
      timestamp,
      level,
      message,
      data
    };

    this.logs.push(logEntry);

    if (this.logs.length > this.maxLogs) {
      this.logs.shift();
    }

    if (this.isDevelopment) {
      console.log(`[${level}] ${message}`, data || '');
    }
  }

  info(message: string, data: unknown = null): void {
    this.log('INFO', message, data);
  }

  warn(message: string, data: unknown = null): void {
    this.log('WARN', message, data);
  }

  /** 只提取错误对象的 message/stack/name，避免直接存完整错误对象；并非敏感字段过滤器。 */
  error(message: string, error: unknown = null): void {
    const errorLike = error as ErrorLike | null;
    const errorData = error ? {
      message: errorLike?.message,
      stack: errorLike?.stack,
      name: errorLike?.name
    } : null;
    this.log('ERROR', message, errorData);
  }

  /** DEBUG 仅开发环境记录，生产环境连内存条目也不写入。 */
  debug(message: string, data: unknown = null): void {
    if (this.isDevelopment) {
      this.log('DEBUG', message, data);
    }
  }

  clearLogs(): void {
    this.logs = [];
  }

  /** 按可选级别返回末尾 limit 条的数组切片，条目与 data 仍是原引用。 */
  getLogs(level: LogLevel | null = null, limit = 100): LogEntry[] {
    let filteredLogs = this.logs;

    if (level) {
      filteredLogs = this.logs.filter(log => log.level === level);
    }

    return filteredLogs.slice(-limit);
  }
}

export const logger = new Logger();

export default {
  logger
};
