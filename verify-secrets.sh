#!/usr/bin/env bash
# verify-secrets.sh — detecta secretos accidentales antes de que lleguen al repo.
# Uso: bash verify-secrets.sh   (la CI lo ejecuta en cada push)
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

# Patrones de secretos conocidos (claves de NVIDIA, OpenAI, AWS, GitHub, Google, Slack, PEM)
PATTERN='(nvapi-[A-Za-z0-9_-]{20,})|(sk-[A-Za-z0-9_-]{20,})|(AKIA[0-9A-Z]{16})|(ghp_[A-Za-z0-9]{36})|(github_pat_[A-Za-z0-9_]{22,})|(AIza[0-9A-Za-z_-]{35})|(xox[abprs]-[A-Za-z0-9-]{10,})|(-----BEGIN [A-Z ]*PRIVATE KEY-----)'

# Permitidos: credenciales ficticias de pruebas/documentación
ALLOW='(nvapi-(EXAMPLE|TEST|FAKE|YOUR|xxx|XXXX))|(sk-(EXAMPLE|TEST|FAKE|YOUR|xxx|XXXX))|(AKIA.*EXAMPLE)|(AIzaSyEXAMPLE)'

if [ -d .git ] && command -v git >/dev/null 2>&1; then
    FILES="$(git ls-files)"
else
    FILES="$(find . -type f \
        -not -path './.git/*' \
        -not -path '*/build/*' \
        -not -path './.gradle/*' \
        -not -name '*.jar' \
        -not -name '*.png' | sed 's|^\./||')"
fi

FOUND=0
while IFS= read -r file; do
    [ -z "$file" ] && continue
    case "$file" in
        verify-secrets.sh) continue ;;
        *.jar|*.png|*.jpg|*.webp|*.keystore|*.jks|*.so|*.dex|*.apk|*.aab) continue ;;
    esac
    [ -f "$file" ] || continue
    MATCHES="$(grep -InE "$PATTERN" "$file" 2>/dev/null | grep -Ev "$ALLOW" || true)"
    if [ -n "$MATCHES" ]; then
        FOUND=1
        echo "POSIBLE SECRETO en $file:"
        echo "$MATCHES" | sed 's/^/    /'
    fi
done <<< "$FILES"

if [ "$FOUND" -eq 1 ]; then
    echo "verify-secrets: FALLO — revisa los archivos indicados antes de hacer commit."
    exit 1
fi
echo "verify-secrets: OK — no se detectaron secretos."
exit 0
