# 7. Segurança e privacidade

## Onde fica cada coisa

| Dado | Onde fica |
|---|---|
| Hábitos, peso, livros, viagem, horários | No iPhone. Com o Drive conectado, também na aba `backup` da sua planilha |
| Resumo diário do relógio | Planilha no seu Drive e cópia no iPhone |
| Histórico bruto dos sensores | No relógio, por 90 dias |
| Tokens | Apps Script, relógio (escrita), iPhone (leitura) e o seu `.env` |

Nada disso está no repositório nem no site publicado.

## Modelo

- Dois tokens de 64 caracteres. O do relógio só grava os dados do relógio. O do PWA lê esses dados e lê e grava o backup do app.
- O script declara só o escopo `spreadsheets.currentonly`: enxerga esta planilha, não o Drive.
- O relógio só aceita configuração vinda do ADB, por exigir a permissão `DUMP`, e só para `script.google.com`.
- `allowBackup=false` no app do relógio.

## Riscos aceitos

- **Token em `localStorage`.** Quem tiver o iPhone desbloqueado consegue ler. Ele dá acesso aos resumos do relógio e ao backup do app.
- **`locke23.github.io` é uma origem só.** Outros sites seus no GitHub Pages podem ler o `localStorage` deste no mesmo navegador. O app instalado no iPhone guarda os dados à parte.
- **`debug.keystore` no repositório.** É uma chave de desenvolvimento com senha pública, usada para que uma atualização não apague o histórico. Serve só para instalar por ADB. Não publique em loja com ela.
- **Tentativas na URL.** O Apps Script não limita por IP. A defesa é o tamanho do token.

## Se algo vazar

Troque o token ([como](02-drive.md#trocar-um-token)). Se vazar o `CLASPRC_JSON`, remova o acesso do clasp em https://myaccount.google.com/permissions.
