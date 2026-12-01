/**
 * 图片懒加载自定义指令（v-lazy-load）
 * 基于 VueUse 的 useIntersectionObserver 监听图片元素进入视口后再赋值 src，减少首屏加载开销
 */
import { useIntersectionObserver } from '@vueuse/core';
import type { Directive } from 'vue';

/** 图片懒加载指令定义 */
export const vLazyLoad: Directive<HTMLImageElement, string> = {
  /**
   * 指令挂载钩子：为目标 img 元素注册交叉观察器，进入视口后设置真实图片地址并停止监听
   *
   * 观察阈值设为 0.1，回调仍以 isIntersecting 判定；这里只定义 mounted，
   * 不处理绑定 URL 更新，也不在本指令中实现图片加载失败回退。
   *
   * @param el 绑定指令的 img DOM 元素
   * @param binding 指令绑定对象，binding.value 为目标图片 URL
   */
  mounted(el, binding) {
    const { stop } = useIntersectionObserver(
      el,
      (entries) => {
        const entry = entries[0];
        if (entry?.isIntersecting) {
          el.src = binding.value;
          stop();
        }
      },
      {
        threshold: 0.1
      }
    );
  }
};
