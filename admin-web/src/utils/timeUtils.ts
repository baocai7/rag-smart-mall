// 日期按浏览器本地时区展示；数字输入按毫秒时间戳解析。三个日期函数会将 0 视为空值返回空串。

/**
 * 格式化为 YYYY-MM-DD HH:mm:ss；空值或无效日期返回空串。
 * @param {string|Date} time - 时间字符串或Date对象
 * @returns {string} 格式化后的时间字符串
 */
export const formatDateTime = (time: string | number | Date | null | undefined): string => {
  if (!time) return '';

  const date = new Date(time instanceof Date ? time.getTime() : time);
  if (isNaN(date.getTime())) return '';

  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  const hours = String(date.getHours()).padStart(2, '0');
  const minutes = String(date.getMinutes()).padStart(2, '0');
  const seconds = String(date.getSeconds()).padStart(2, '0');

  return `${year}-${month}-${day} ${hours}:${minutes}:${seconds}`;
};

/**
 * 格式化为 YYYY-MM-DD；空值或无效日期返回空串。
 * @param {string|Date} time - 时间字符串或Date对象
 * @returns {string} 格式化后的日期字符串
 */
export const formatDate = (time: string | number | Date | null | undefined): string => {
  if (!time) return '';

  const date = new Date(time instanceof Date ? time.getTime() : time);
  if (isNaN(date.getTime())) return '';

  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');

  return `${year}-${month}-${day}`;
};

/**
 * 格式化为 HH:mm:ss；空值或无效日期返回空串。
 * @param {string|Date} time - 时间字符串或Date对象
 * @returns {string} 格式化后的时间字符串
 */
export const formatTime = (time: string | number | Date | null | undefined): string => {
  if (!time) return '';

  const date = new Date(time instanceof Date ? time.getTime() : time);
  if (isNaN(date.getTime())) return '';

  const hours = String(date.getHours()).padStart(2, '0');
  const minutes = String(date.getMinutes()).padStart(2, '0');
  const seconds = String(date.getSeconds()).padStart(2, '0');

  return `${hours}:${minutes}:${seconds}`;
};

/**
 * 将秒数格式化为时分秒，非正值返回 00:00:00；调用方应提供有限整数秒，小时不限制在 24 内。
 * @param {number} seconds - 剩余秒数
 * @returns {string} 格式化后的时间字符串
 */
export const formatDuration = (seconds: number): string => {
  if (!seconds || seconds <= 0) return '00:00:00';

  const hours = Math.floor(seconds / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  const secs = seconds % 60;

  return `${String(hours).padStart(2, '0')}:${String(minutes).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
};

export default {
  formatDateTime,
  formatDate,
  formatTime,
  formatDuration
};
