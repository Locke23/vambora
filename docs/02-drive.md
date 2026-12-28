# 2. Drive

## Criar a planilha e o script

1. Crie uma planilha no Google Drive, por exemplo "Vambora relógio". Não compartilhe.
2. Extensões > **Apps Script**. Apague o conteúdo e cole [`drive/Code.gs`](../drive/Code.gs).
3. Configurações do projeto > marque **Mostrar arquivo de manifesto "appsscript.json"**. No editor, troque o conteúdo dele por [`drive/appsscript.json`](../drive/appsscript.json).
4. Selecione a função `setup` e clique em **Executar**. O Google avisa que o app não foi verificado, porque ele é só seu: Avançado > Acessar o projeto.
5. O registro de execução mostra dois tokens. Guarde os dois num gerenciador de senhas.
   - `WRITE_TOKEN`: vai no relógio.
   - `READ_TOKEN`: vai no PWA.
6. **Implantar > Nova implantação > App da Web**. Executar como: **você**. Quem pode acessar: **qualquer pessoa**. Copie a URL que termina em `/exec`.

"Qualquer pessoa" vale para a URL, não para a planilha. Sem token, o script não lê nem grava.

## Conferir

```bash
cp .env.example .env   # preencha API_URL, WRITE_TOKEN e READ_TOKEN
scripts/testar-drive.sh
```

Esperado: as duas primeiras respostas com `"ok":true` e a última com `"error":"token"`.

## Ligar o PWA

No app instalado: Ajustes > Relógio. Cole a URL e o `READ_TOKEN` e toque em **Atualizar agora**.

## Atualizar o script

Se o PWA mostrar "Atualize o Apps Script para ativar o backup", a implantação ainda está com o código antigo.

- **À mão:** cole o código novo e use Implantar > **Gerenciar implantações** > Editar > Versão: Nova. "Nova implantação" criaria outra URL.
- **Pelo GitHub:** veja abaixo.

### Publicação automática (opcional)

1. Ative a API em https://script.google.com/home/usersettings.
2. No computador: `npx @google/clasp@3.4.1 login`. Isso cria `~/.clasprc.json`.
3. Crie os secrets no GitHub:

| Secret | Onde achar |
|---|---|
| `CLASPRC_JSON` | conteúdo de `~/.clasprc.json` |
| `SCRIPT_ID` | Configurações do projeto > ID do script |
| `DEPLOYMENT_ID` | Gerenciar implantações > ID da implantação |

`CLASPRC_JSON` dá acesso aos seus projetos do Apps Script. Se preferir não guardar essa credencial no GitHub, publique à mão: o script muda pouco.

## Trocar um token

Configurações do projeto > Propriedades do script: apague `WRITE_TOKEN` ou `READ_TOKEN`, rode `setup` de novo e atualize o relógio (`scripts/relogio.sh`) ou o PWA.
