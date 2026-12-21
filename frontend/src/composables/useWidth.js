import { onBeforeUnmount, onMounted, ref } from 'vue';

/** Ancho en píxeles de un elemento, que sigue a su contenedor (los gráficos SVG se dibujan en píxeles reales, sin escalar el texto). */
export function useWidth(target, fallback = 320) {
    const width = ref(fallback);
    let observer;
    onMounted(() => {
        const read = () => (width.value = Math.max(120, Math.floor(target.value?.clientWidth || fallback)));
        read();
        observer = new ResizeObserver(read);
        observer.observe(target.value);
    });
    onBeforeUnmount(() => observer?.disconnect());
    return width;
}
