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

class Logger {
  private logs: LogEntry[] = [];
  private maxLogs = 1000;
  private isDevelopment: boolean = import.meta.env.DEV;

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

  error(message: string, error: unknown = null): void {
    const errorLike = error as ErrorLike | null;
    const errorData = error ? {
      message: errorLike?.message,
      stack: errorLike?.stack,
      name: errorLike?.name
    } : null;
    this.log('ERROR', message, errorData);
  }

  debug(message: string, data: unknown = null): void {
    if (this.isDevelopment) {
      this.log('DEBUG', message, data);
    }
  }

  clearLogs(): void {
    this.logs = [];
  }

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
