# Modelo de seguridad de Create

1. **Claves de API**
   - Generación de DEK AES-256 en el primer uso, envuelta por clave maestra no exportable en AndroidKeyStore (`AndroidKeystoreKeyWrapper`).
   - En la base de datos solo hay `ciphertextB64` + `ivB64`; el secreto en claro existe solo en memoria.
   - Fingerprint (SHA-256 truncado) para deduplicar sin exponer. Logs con `maskSecret`.
2. **Backups** (bloque I): blob cifrado con clave derivada de passphrase (PBKDF2-HmacSHA256 200k + AES-GCM). Importar con passphrase errónea falla sin filtrar (AEADBadTagException → AUTH).
3. **Sandbox** (`:sandbox`): denylist dura (su/sudo/pm/am/`rm -rf`/`curl|sh`…), rutas canónicas dentro del fsRoot del proyecto, timeout de 5 s con destrucción del proceso, salida truncada.
4. **Red**: allowlist de hosts para web_fetch, toolchains y actualizaciones; contenido web envuelto como NO CONFIABLE (anti prompt-injection).
5. **Aprobaciones humanas**: EXEC/NETWORK/DESTRUCTIVE piden confirmación salvo política automática; los tool calls se deduplican (`executed_tool_calls`) para no ejecutar nada dos veces.
6. **Toolchains y updates**: solo índice firmado Ed25519 (o allowlist builtin), sha256 verificado, intercambio atómico con prueba de humo y rollback. Índice inválido = kill switch del catálogo remoto.
7. **Modo seguro**: tras 2 arranques fallidos, la app arranca sin bootstrap de red ni descargas hasta un arranque sano.
8. **Almacenamiento**: solo SAF + filesDir privado; nunca `MANAGE_EXTERNAL_STORAGE`. Flavor `play` sin descarga de código ejecutable.
9. **WebView**: contenido de juegos servido por `WebViewAssetLoader` en el proceso `:game`; sin `file://`; render cae controlado (`onRenderProcessGone`).
10. **Exportación**: los artefactos se comparten vía FileProvider; nunca se incluyen claves ni keystores.
