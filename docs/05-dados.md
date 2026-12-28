# 5. Contrato de dados

Uma URL, sempre `POST` com JSON no corpo e `Content-Type: text/plain`.

## Gravar

```json
{ "op": "write", "token": "WRITE_TOKEN", "days": [ { "date": "2027-01-06", "at": 1799247600000, "steps": 9120 } ] }
```

Resposta: `{ "ok": true, "saved": 1 }`. `saved` conta só os dias aceitos. Até 70 dias por pedido.

## Ler

```json
{ "op": "read", "token": "READ_TOKEN", "from": "2027-01-01", "to": "2027-01-31" }
```

Resposta: `{ "ok": true, "days": [ ... ] }`. O campo `hr5` não volta na leitura; ele fica na planilha.

## Backup do PWA no Drive

As duas operações usam o `READ_TOKEN`.

```json
{ "op": "save", "token": "READ_TOKEN", "date": "2027-01-06", "data": "{...}" }
{ "op": "load", "token": "READ_TOKEN", "date": "2027-01-06" }
```

`data` é o JSON do app em texto, até 405 mil caracteres. `save` substitui o do mesmo dia. `load` sem `date` devolve o mais recente, com `dates` listando os disponíveis; sem nenhum, `data` vem `null`.

## Erros

| `error` | Significado |
|---|---|
| `token` | Token errado ou `setup` não foi executado |
| `days`, `range`, `data` | Data ou lista inválida |
| `busy` | Outro envio em andamento. O relógio tenta de novo |
| `op`, `invalid` | Pedido malformado ou erro interno. Veja Execuções no Apps Script |

## Documento do dia

Todos os campos são opcionais, menos `date` e `at`.

| Campo | Tipo | Descrição |
|---|---|---|
| `date` | `AAAA-MM-DD` | Dia no fuso do relógio |
| `at` | ms | Quando o documento foi montado |
| `steps`, `floors` | número | Total do dia |
| `dist`, `elev` | metros | Distância e ganho de elevação |
| `kcal` | número | Calorias totais do dia, com o repouso |
| `hr` | objeto | `min`, `max`, `avg`, `rest`. Repouso é o percentil 5 das médias de 5 min, com ao menos 2 h de dados |
| `hr5` | 288 posições | Batimento médio a cada 5 min, `null` sem leitura |
| `sleep` | objeto | `min`, `start`, `end`, `spans`. Das 18h da véspera às 18h do dia. Junta despertares de até 20 min |
| `hrv` | ms | RMSSD médio da noite |
| `skin` | °C | Média da temperatura da pele à noite |
| `spo2` | % | Última medida do dia |
| `bia` | objeto | `weight`, `fatPct`, `fatKg`, `musclePct`, `muscleKg`, `leanKg`, `water` (L), `bmr` (kcal) |
| `workouts` | lista | `type`, `start`, `min`, `kcal`, `avg`, `max` |

Tipos de treino: `strength`, `treadmill`, `hiit`, `bike`, `walk`.

## Planilha

Aba `dias`, uma linha por data. As colunas da esquerda são para você ler e fazer gráficos. A última, `json`, é a que o sistema usa: não edite.

Aba `backup`, uma linha por dia, no máximo 30. O conteúdo é dividido em pedaços de 45 mil caracteres por causa do limite por célula. Não edite.

## Backup do PWA

JSON com `v`, `h` (hábitos por data), `w` (medidas), `books`, `trip`, `mark` (data importante), `shop`, `por` (potes), `cfg`, `hab`, `wd` (dados do relógio) e `auto` (hábitos já marcados pelo relógio). Para restaurar, `h`, `w`, `hab` e `books` são obrigatórios.
