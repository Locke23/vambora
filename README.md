# Vambora

Rotina, treino, marmitas, livros e viagem de 2027 num app só, com os dados do Galaxy Watch 7 entrando sozinhos.

```mermaid
flowchart LR
  W["Galaxy Watch 7<br/>app Kotlin"] -- "Wi-Fi, a cada 30 min" --> S["Apps Script<br/>na sua conta Google"]
  S <--> P[("Planilha<br/>no seu Drive")]
  A["PWA no iPhone"] -- "lê ao abrir" --> S
```

Sem servidor e sem banco pago: Google Drive, GitHub Actions e GitHub Pages, dentro das cotas gratuitas.

| Pasta | O que é |
|---|---|
| [`pwa/`](pwa) | App instalável, em HTML, CSS e JavaScript puros, sem etapa de build |
| [`drive/`](drive) | Apps Script que grava e lê a planilha |
| [`watch/`](watch) | App Wear OS que coleta os sensores |
| [`scripts/`](scripts) | Instalar no relógio e conferir o Drive |
| [`docs/`](docs) | Documentação |

## Começar

1. [PWA](docs/01-pwa.md): publicar, instalar no iPhone e carregar seu perfil.
2. [Drive](docs/02-drive.md): criar a planilha e publicar o script. Uns 10 minutos.
3. [Relógio](docs/03-relogio.md): baixar o APK, instalar por Wi-Fi e configurar.

O PWA funciona sozinho. Drive e relógio podem ficar para depois.

## Referência

- [Arquitetura e decisões](docs/04-arquitetura.md)
- [Contrato de dados](docs/05-dados.md)
- [Workflows, secrets e releases](docs/06-workflows.md)
- [Segurança e privacidade](docs/07-seguranca.md)
- [Problemas comuns](docs/08-problemas.md)

## Desenvolver

```bash
cd pwa && npm ci && npm run dev          # http://127.0.0.1:4173
npx playwright install chromium && npm test
cd .. && node --test drive/code.test.mjs # Apps Script com serviços simulados
scripts/build.sh                         # APK do relógio, ou abra watch/ no Android Studio
```

Requisitos: Node 22 e Android Studio (ou JDK 17 com o Android SDK).

## O que ainda não foi validado

- O app do relógio já roda num Galaxy Watch 7, mas a coleta de vários dias, a noite inteira e a bateria ainda não foram conferidas. Veja a [lista de conferência](docs/03-relogio.md#6-conferir-no-aparelho).
- O código dos sensores da Samsung (`watch/app/src/samsung`) confere com o SDK 1.4.1, mas o CI não compila essa parte, porque roda sem o SDK.
- O Apps Script foi testado com serviços do Google simulados. `scripts/testar-drive.sh` confere a implantação real.
