// Giả lập Web Storage cho môi trường Node (localStorage / sessionStorage)
export function installStorage() {
    for (const name of ['localStorage', 'sessionStorage']) {
        const data = new Map();
        globalThis[name] = {
            getItem: (k) => (data.has(k) ? data.get(k) : null),
            setItem: (k, v) => data.set(k, String(v)),
            removeItem: (k) => data.delete(k),
            clear: () => data.clear(),
        };
    }
}
