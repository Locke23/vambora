# 6. Workflows

| Workflow | Quando roda | O que faz |
|---|---|---|
| `ci.yml` | PR e push na `main` | Testa PWA, Apps Script e scripts; testa e compila o app do relógio |
| `relogio.yml` | Chamado pelo CI e pela Release, ou à mão | Testes na JVM e APK como artefato por 14 dias |
| `pages.yml` | Push na `main` que mexe em `pwa/`, ou à mão | Testa e publica no GitHub Pages |
| `drive.yml` | Push na `main` que mexe em `drive/`, ou à mão | Testa e atualiza a implantação com clasp, se houver secrets |
| `release.yml` | Tag `v*` | Compila e cria a Release com APK e SHA-256 |

O Dependabot abre PRs mensais para actions, npm e Gradle.

## Secrets e variáveis

Todos opcionais. Sem eles o passo é pulado com um aviso, e o workflow continua verde.

| Nome | Tipo | Para quê |
|---|---|---|
| `SAMSUNG_AAR_URL`, `SAMSUNG_AAR_SHA256` | secret | Compilar com os sensores da Samsung |
| `CLASPRC_JSON`, `SCRIPT_ID`, `DEPLOYMENT_ID` | secret | Publicar o Apps Script |
| `PAGES` | variável | `on` publica o PWA com repositório privado em plano pago |

Tokens do relógio e do PWA **não** vão no GitHub.

## Criar uma versão

```bash
git tag v1.0.0 && git push origin v1.0.0
```

## Cuidados adotados

- Actions fixadas por SHA, com a versão no comentário. O Dependabot atualiza os dois.
- `permissions` mínimo por workflow, e escrita só no job que precisa.
- `persist-credentials: false` no checkout.
- O AAR baixado é conferido por SHA-256.
- Secrets passam por variável de ambiente, nunca interpolados no script.
- PR de fork não recebe secrets.

## Recomendado

Settings > Rules: exigir PR e os checks do CI na `main`.
