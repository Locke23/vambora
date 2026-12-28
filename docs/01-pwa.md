# 1. PWA

## Publicar

O workflow **Publicar PWA** envia `pwa/site` para o GitHub Pages.

- **Repositório público:** Settings > Pages > Source: **GitHub Actions**. Depois, Actions > Publicar PWA > Run workflow.
- **Repositório privado:** o Pages exige plano pago. Se você tem, crie a variável `PAGES` com valor `on` em Settings > Secrets and variables > Actions > Variables. Sem ela, o workflow é pulado.

Endereço: `https://locke23.github.io/vambora/`. O site é público mesmo quando o repositório é privado. Ele não contém nenhum dado seu.

## Instalar no iPhone

1. Abra o endereço no Safari.
2. Compartilhar > **Adicionar à Tela de Início**.
3. Abra pelo ícone. Só então comece a preencher: o Safari e o app instalado guardam dados separados.

## Carregar o perfil

O código traz horários genéricos. Seus horários e datas ficam num arquivo JSON fora do repositório (`pessoal*.json` está no `.gitignore`).

Ajustes > Backup > **Restaurar de um arquivo**. Restaurar substitui o que já estiver no app, então faça isso antes de usar.

## O que cada aba faz

| Aba | Conteúdo |
|---|---|
| Hoje | Hábitos com anel, dados do relógio, agenda do dia. Toque em outro dia da semana para corrigir |
| Rotina | A semana tipo, dia a dia. Muda conforme os dias presenciais e horários de Ajustes |
| Corpo | Peso, cintura, linha de referência, fases e composição corporal do relógio |
| Marmitas | 4 cardápios em rodízio, quantidade de potes e lista de compras calculada |
| Metas | 4 livros, viagem com checklist e poupança mensal, mapa do ano |

## Hábitos marcados pelo relógio

| Hábito | Regra |
|---|---|
| Treino | Soma dos treinos do dia de 20 min ou mais |
| 8 mil passos | 8.000 passos ou mais, nos dias em que o hábito vale |
| Dormi no horário | Sono começou entre 18h e 30 min depois da hora de dormir. Marca o dia em que a noite começou |

Cada um é marcado uma vez só. Se você desmarcar, fica desmarcado.

## Backup

Os dados ficam só no aparelho, no `localStorage`. Ajustes > **Salvar backup** abre o compartilhamento do iPhone: escolha Drive ou Arquivos. O token do relógio não vai no backup. Apagar o app da Tela de Início apaga os dados.

## Mudar o conteúdo

Está tudo em `pwa/site/index.html`, em constantes no começo do script:

| Constante | O que é |
|---|---|
| `CFG` | Horários e dias presenciais padrão |
| `HAB` | Hábitos padrão. `d` são os dias, 0 = segunda |
| `TR` | Treino de cada dia |
| `PH`, `RATE` | Fases do corpo e ritmo semanal (0,45%) |
| `F`, `MN` | Alimentos (kcal e proteína por 100 g crus, valores aproximados) e cardápios |
| `TRIP` | Checklist da viagem |
| `blocks()` | Montagem da agenda |
