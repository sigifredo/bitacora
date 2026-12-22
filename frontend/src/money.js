const currency = digits => new Intl.NumberFormat('es-CO', { style: 'currency', currency: 'COP', minimumFractionDigits: digits, maximumFractionDigits: digits });
const number = digits => new Intl.NumberFormat('es-CO', { minimumFractionDigits: digits, maximumFractionDigits: digits });
const [whole, withCents] = [currency(0), currency(2)];
const [plainWhole, plainWithCents] = [number(0), number(2)];

/** Centavos a texto con moneda («$ 1.234.567» o «$ 1.234.567,50»): los decimales solo aparecen si hay centavos, y entonces son dos. */
export const formatMoney = cents => (cents % 100 === 0 ? whole : withCents).format(cents / 100);

/** Centavos a texto sin símbolo, para los campos de entrada («1.234.567,50»). */
export const formatPlain = cents => (cents % 100 === 0 ? plainWhole : plainWithCents).format(cents / 100);

/**
 * Texto a centavos, en formato es-CO: el punto separa miles y la coma los decimales («1.234.567,50»). Un único punto con una o
 * dos cifras detrás se toma como decimal («12.5»). Devuelve null si el texto no es un importe válido.
 */
export function parseMoney(text) {
    let s = String(text ?? '').replace(/[$\s]/g, '');
    if (s === '') return null;
    if (s.includes(',')) s = s.replace(/\./g, '').replace(',', '.');
    else if (/^-?\d{1,3}(\.\d{3})+$/.test(s)) s = s.replace(/\./g, '');
    const m = /^(-?)(\d+)(?:\.(\d{1,2}))?$/.exec(s);
    if (!m) return null;
    const cents = Number(m[2]) * 100 + Number((m[3] ?? '').padEnd(2, '0'));
    if (!Number.isSafeInteger(cents) || cents > 10_000_000_000_000) return null;
    return m[1] ? -cents : cents;
}
