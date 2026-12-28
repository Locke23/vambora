# 8. Problemas comuns

## PWA

| Sintoma | O que fazer |
|---|---|
| "Publicar PWA" aparece como pulado | Repositório privado. Veja [Publicar](01-pwa.md#publicar) |
| Erro no `configure-pages` | Settings > Pages > Source: GitHub Actions |
| Dados sumiram depois de instalar | Foram preenchidos no Safari. Salve o backup lá e restaure no app |
| Versão antiga aparece | Feche e abra o app com internet |
| "Token recusado" | Use o `READ_TOKEN`, não o de escrita |
| "Sem conexão com o Drive" | A URL precisa terminar em `/exec` e o acesso ser "qualquer pessoa" |
| "O Drive respondeu com erro: implantação" | A resposta não é JSON. Refaça a implantação com "qualquer pessoa" |

## Relógio

| Sintoma | O que fazer |
|---|---|
| "Drive não configurado" | Rode `scripts/relogio.sh` |
| "Drive recusou (token)" | Use o `WRITE_TOKEN` |
| "Drive recusou (confira a implantação)" | A URL respondeu uma página do Google, não JSON. Refaça a implantação |
| "Ligue o modo dev do Health Platform" | [Passo 3](03-relogio.md#3-preparar-o-relógio) |
| Faltam os botões Modo noite, Composição e SpO2 | APK compilado sem o SDK da Samsung |
| Passos parados | Abra o app e confira a permissão "o tempo todo" |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Já há um APK com outra assinatura. Envie os dados, depois `adb uninstall br.vambora.watch` (apaga o histórico local) |
| Bioimpedância não termina | Pele seca, relógio mais alto no pulso, dedos nos dois botões sem tocar o outro braço |

Logs do relógio:

```bash
adb logcat --pid="$(adb shell pidof br.vambora.watch)"
```

## Apps Script

Veja **Execuções** no editor. Se a planilha tiver a coluna `json` editada à mão e quebrada, apague a linha: o relógio reenvia os últimos dias.
