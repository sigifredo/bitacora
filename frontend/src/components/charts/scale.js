/** Escala vertical con marcas «redondas»: devuelve el mínimo y el máximo ampliados y las marcas entre ambos. */
export function niceScale(min, max, count = 4) {
    if (min === max) {
        max = min + 1;
    }
    const raw = (max - min) / count;
    const pow = 10 ** Math.floor(Math.log10(raw));
    const step = [1, 2, 2.5, 5, 10].map(m => m * pow).find(s => s >= raw);
    const lo = Math.floor(min / step) * step;
    const hi = Math.ceil(max / step) * step;
    const ticks = [];
    for (let v = lo; v <= hi + step / 2; v += step) ticks.push(Math.round(v * 1e6) / 1e6);
    return { min: lo, max: hi, ticks };
}

const compact = new Intl.NumberFormat('es-CO', { notation: 'compact', maximumFractionDigits: 1 });
/** Marca del eje en pesos, compacta («500 mil», «1,5 M»); recibe centavos. */
export const axisLabel = cents => compact.format(cents / 100);

/** Barra con el extremo superior redondeado (4 px) y la base recta, como pide el sistema de gráficos. */
export function columnPath(x, y, w, h, r = 4) {
    const rr = Math.min(r, w / 2, h);
    return `M${x},${y + h} V${y + rr} Q${x},${y} ${x + rr},${y} H${x + w - rr} Q${x + w},${y} ${x + w},${y + rr} V${y + h} Z`;
}
