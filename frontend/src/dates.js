const pad = n => String(n).padStart(2, '0');

/** Fecha de hoy en hora local (YYYY-MM-DD). `toISOString()` daría la de UTC, que en Colombia adelanta el día desde las 19:00. */
export function today() {
    const d = new Date();
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

/** Una tarea está vencida si tiene fecha límite anterior a hoy y no está en una fase cerrada. */
export const isOverdue = t => !!t.due_date && !t.is_closed && t.due_date < today();

/** Mes actual en hora local (YYYY-MM). */
export const currentMonth = () => today().slice(0, 7);

/** Desplaza un mes `YYYY-MM` en `n` meses (negativo hacia atrás). */
export function shiftMonth(month, n) {
    const [y, m] = month.split('-').map(Number);
    const d = new Date(y, m - 1 + n, 1);
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}`;
}

/** «marzo de 2026» para un mes `YYYY-MM`. */
export function monthLabel(month) {
    const [y, m] = month.split('-').map(Number);
    return new Date(y, m - 1, 1).toLocaleDateString('es-CO', { month: 'long', year: 'numeric' });
}

/** Días enteros desde hoy hasta una fecha `YYYY-MM-DD` (negativo si ya pasó). */
export function daysUntil(date) {
    const [y, m, d] = date.split('-').map(Number);
    const [ty, tm, td] = today().split('-').map(Number);
    return Math.round((new Date(y, m - 1, d) - new Date(ty, tm - 1, td)) / 86400000);
}

/** «hoy», «mañana», «en 3 días» o «hace 2 días» para una fecha `YYYY-MM-DD`. */
export function relativeDay(date) {
    const d = daysUntil(date);
    if (d === 0) return 'hoy';
    if (d === 1) return 'mañana';
    return d > 0 ? `en ${d} días` : `hace ${-d} ${d === -1 ? 'día' : 'días'}`;
}

/**
 * «24 dic», con el año solo si no es el actual; «ayer», «hoy» o «mañana» si está a un día. Con `relative = false` da
 * siempre el día y el mes, para frases como «venció el …».
 */
export function formatDate(date, relative = true) {
    if (!date) return '';
    const near = relative && { '-1': 'ayer', 0: 'hoy', 1: 'mañana' }[daysUntil(date)];
    if (near) return near;
    const [y, , d] = date.split('-').map(Number);
    return `${d} ${monthShort(date.slice(0, 7))}${y === Number(today().slice(0, 4)) ? '' : ` ${y}`}`;
}

/** Suma `n` días a una fecha `YYYY-MM-DD`. */
export function addDays(date, n) {
    const [y, m, d] = date.split('-').map(Number);
    const r = new Date(y, m - 1, d + n);
    return `${r.getFullYear()}-${pad(r.getMonth() + 1)}-${pad(r.getDate())}`;
}

/** «ene» o «ene 26» para un mes `YYYY-MM`. */
export function monthShort(month, withYear = false) {
    const [y, m] = month.split('-').map(Number);
    const name = new Date(y, m - 1, 1).toLocaleDateString('es-CO', { month: 'short' }).replace('.', '').slice(0, 3);
    return withYear ? `${name} ${String(y).slice(2)}` : name;
}
