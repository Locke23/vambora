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

Com o Drive conectado, o backup é automático. Uma cópia vai para a aba `backup` da planilha cerca de 15 s depois de cada mudança e ao sair do app. Fica uma por dia, dos últimos 30 dias.

- **Celular novo ou app reinstalado:** conecte o Drive em Ajustes > Relógio. O app encontra o backup e pergunta em Hoje se você quer restaurar. Até você responder, nada é enviado.
- **Voltar a um dia anterior:** Ajustes > Backup > **Restaurar do Drive**.
- **Cópia em arquivo:** Ajustes > **Salvar arquivo**.

O token não vai em nenhuma cópia. Sem o Drive conectado, os dados ficam só no aparelho, e apagar o app apaga tudo.

## Resumo da semana

Rotina > **Resumo da semana**, ou o atalho que aparece em Hoje no domingo e na segunda. Compara cada número com a semana ou medida anterior e dá uma sugestão por vez, nesta ordem:

1. Perda acima de 1% por semana: comer mais.
2. Repouso 5 BPM acima das 3 semanas anteriores (ou 3 BPM com HRV 10% menor ou sono curto): descansar.
3. Sono médio abaixo de 6h30: dormir mais.
4. Peso parado com menos de 70% dos treinos ou das marmitas em 14 dias: acertar a rotina.
5. Peso parado com a rotina em dia: tirar uns 150 kcal ou somar 1.500 passos.

Cintura caindo com peso parado conta como progresso. Depois de 12% de perda, a sugestão passa a ser manutenção. As regras estão em `advice()`.

## Tendências

Na aba Corpo: sono, batimento em repouso, HRV (30 dias) e gordura (90 dias). Toque no gráfico para ver o valor de um dia.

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
