import { useIntersectionObserver } from '@vueuse/core';
import type { Directive } from 'vue';

export const vLazyLoad: Directive<HTMLImageElement, string> = {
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
