const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

test('site text uses the Pretendard stack', () => {
    const root = path.resolve(__dirname, '../..');
    const folders = ['scripts/css', 'src/main/resources/static/css', 'src/main/resources/templates'];
    const bundles = new Set(['site.css', 'triples.css', 'objekt.css', 'gravity.css']);
    for (const folder of folders) {
        for (const file of fs.readdirSync(path.join(root, folder), { recursive: true })) {
            if (!/\.(?:css|mustache|html)$/.test(file) || bundles.has(path.basename(file))) continue;
            const source = fs.readFileSync(path.join(root, folder, file), 'utf8');
            for (const [, declaration] of source.matchAll(/(?:^|[\s;{])(?:font(?:-family)?|--font-[\w-]+)\s*:\s*([^;{}\n]+)/g)) {
                assert.doesNotMatch(declaration, /JetBrains Mono|Menlo|\bmonospace\b/i, file);
                if (/\bsystem-ui\b/i.test(declaration)) assert.match(declaration, /Pretendard/i, file);
            }
        }
    }
    const tokens = fs.readFileSync(path.join(root, 'scripts/css/tokens.css'), 'utf8');
    assert.match(tokens, /--font-mono:\s*var\(--font-sans\)/);
});
