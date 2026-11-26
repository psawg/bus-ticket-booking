import { defineConfig } from 'vite';
import { readdirSync } from 'node:fs';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('.', import.meta.url));

// Mỗi file .html ở thư mục gốc là 1 trang (multi-page app, không dùng framework)
const pages = Object.fromEntries(
    readdirSync(root)
        .filter((file) => file.endsWith('.html'))
        .map((file) => [file.replace('.html', ''), resolve(root, file)])
);

export default defineConfig({
    server: { port: 5173, strictPort: true },
    preview: { port: 5173, strictPort: true },
    build: { rollupOptions: { input: pages } },
});
