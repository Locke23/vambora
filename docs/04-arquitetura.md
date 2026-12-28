# 4. Arquitetura e decisões

## Fluxo

```mermaid
sequenceDiagram
  participant HS as Health Services
  participant W as App do relógio
  participant S as Apps Script
  participant P as Planilha
  participant A as PWA
  HS->>W: lotes de batimento, passos e sono
  W->>W: SQLite, 90 dias
  loop a cada 30 min, com rede
    W->>S: POST write, dias inteiros
    S->>P: uma linha por data
  end
  A->>S: POST read, últimos 45 dias
  S-->>A: resumo por dia
  A->>A: marca hábitos e guarda no aparelho
```

## App do relógio

| Arquivo | Papel |
|---|---|
| `Passive.kt` | Coleta 24 h pelo Health Services e registro após reiniciar |
| `SessionService.kt` | Treino e modo noite em serviço de primeiro plano |
| `Sensors.kt` | Interface dos sensores da Samsung |
| `src/samsung`, `src/stub` | Implementação real ou vazia, escolhida pela presença do AAR |
| `MainActivity.kt` | Telas, navegação e batimento ao vivo com o app aberto |
| `Ui.kt` | Cores, ícones, anel, listas curvas e textos. Medidas numa tela de 480 x 480 |
| `Calc.kt` | Sono, HRV, médias e repouso. Puro, com testes na JVM |
| `Db.kt` | SQLite e montagem do documento do dia |
| `Sync.kt` | Envio e leitura da configuração |
| `ConfigReceiver.kt` | Configuração por ADB |

## Decisões

**Planilha com Apps Script, sem AWS.** Custo zero, dados visíveis e gráficos prontos. Em troca, cada chamada leva alguns segundos e as cotas são do Google. Para uma pessoa e um envio a cada 30 min, sobra.

**Script no meio, sem gravar direto no Drive.** Gravar direto exigiria login Google no relógio e no PWA. O script roda como você e só enxerga esta planilha.

**O relógio envia o dia inteiro, não eventos.** O envio é idempotente: repetir não duplica. O campo `at` decide qual versão vale, então um envio atrasado não sobrescreve um mais novo. Dias sem rede entram no próximo envio, até 60 dias.

**Campo ausente não apaga.** Se o relógio perder o banco local, os campos que não vierem continuam na planilha. Os que vierem substituem.

**Leitura por POST.** Mantém o token fora da URL. Sem cabeçalho extra não há preflight de CORS, que o Apps Script não responde.

**Erro no corpo.** O Apps Script sempre responde HTTP 200. Os clientes olham `ok`.

**PWA sem framework.** Um arquivo, sem build e sem dependência em produção. As dependências de `pwa/package.json` são só de teste.

**Interface em Views, sem Compose.** As telas são poucas e desenhadas sob medida. Sem Compose o APK fica menor e há menos dependências para atualizar.

**Tela apagada.** Só treino e modo noite continuam visíveis com o braço abaixado, atualizando uma vez por minuto.

**Sem segredo no APK.** URL, token, altura e ano de nascimento chegam por ADB depois de instalar.

## Limites conhecidos

- O sono vem do estado "dormindo" do Health Services. É estimativa e não tem fases.
- HRV e temperatura só existem nas noites em Modo noite.
- O que o Samsung Health já gravou não é importado.
- ECG e sinais brutos ficaram de fora: ocupam muito e não ajudam na rotina.
- O modo desenvolvedor do Health Platform é pensado pela Samsung para testes. Uma atualização pode mudar isso.
- O conteúdo do PWA (fases, checklist, prazos) é de 2027.
