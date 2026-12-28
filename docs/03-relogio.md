# 3. Relógio

O Watch 7 precisa já estar ativado. O app não depende de celular: usa o Wi-Fi do próprio relógio.

## 1. Baixar o APK

Actions > **APK do relógio** (ou o último **CI**) > artefato `vambora-watch`. Nas versões com tag, o APK fica em Releases.

## 2. SDK da Samsung (opcional, recomendado)

Sem ele o app coleta batimento, passos, distância, calorias, andares, sono e treinos. Com ele entram bioimpedância, SpO2, HRV e temperatura da pele.

Baixe o **Samsung Health Sensor SDK** em https://developer.samsung.com/health/sensor e pegue o `samsung-health-sensor-api.aar`. Ele não pode ser redistribuído, por isso não está aqui. Escolha um caminho:

- **Compilar no computador:** copie para `watch/app/libs/`, com ou sem a versão no nome, e rode `scripts/build.sh`. O git ignora o arquivo.
- **Compilar no GitHub:** guarde o arquivo num endereço privado com link de download direto e crie os secrets `SAMSUNG_AAR_URL` e `SAMSUNG_AAR_SHA256` (`sha256sum arquivo.aar`).

## 3. Preparar o relógio

1. Configurações > Sobre o relógio > Informações do software: toque 5 vezes em **Versão do software**.
2. Opções do desenvolvedor: ligue **Depuração ADB** e **Depuração por Wi-Fi**.
3. Com o SDK da Samsung: Configurações > Apps > **Health Platform**, toque umas 10 vezes no título até aparecer **[Dev mode]**. Sem isso a Samsung só libera os sensores para parceiros registrados.

## 4. Conectar

Computador e relógio na mesma rede Wi-Fi. O `adb` vem no [Platform Tools](https://developer.android.com/tools/releases/platform-tools).

```bash
adb pair IP:PORTA CODIGO     # tela "Parear novo dispositivo"
adb connect IP:PORTA         # a porta da tela principal, diferente da anterior
```

## 5. Instalar e configurar

Preencha o `.env` (`API_URL`, `WRITE_TOKEN` e, para a bioimpedância, `HEIGHT_CM`, `BIRTH_YEAR` e `GENDER`):

```bash
scripts/relogio.sh vambora-watch.apk
```

Aceite as permissões e escolha **Permitir o tempo todo** para os sensores. Para mudar só a configuração, rode o script sem o APK. Depois, desligue a depuração por Wi-Fi.

## 6. Conferir no aparelho

- [ ] A tela inicial mostra os passos e "Enviado às HH:MM" depois de **Enviar agora**.
- [ ] A linha de hoje aparece na planilha.
- [ ] Os passos continuam subindo com o app fechado.
- [ ] Reiniciar o relógio não interrompe a coleta.
- [ ] Um treino curto aparece no PWA.
- [ ] A bioimpedância fica perto da medida da academia. A documentação da Samsung não explica os valores de `GENDER`: usei 1 = masculino, 0 = feminino. Se o resultado vier estranho, troque e compare.
- [ ] A bateria aguenta uma noite em **Modo noite**.

## Usar no dia a dia

| Botão | Quando |
|---|---|
| Treinar | Começo e fim de cada treino. Encerrar pede um segundo toque |
| Modo noite | Ao deitar. Toque em Acordei ao levantar; ele para sozinho em 11 h |
| Medir o corpo | Uma vez por semana, em jejum, no mesmo horário |
| Oxigênio | Quando quiser, com o braço apoiado |
| Enviar agora | Para não esperar o envio de 30 em 30 min |

Toque nos passos, ou deslize para cima, para abrir Hoje, onde ficam os quatro últimos botões. Deslize para a direita para voltar.

As zonas de batimento usam 220 menos a idade. Para usar seu máximo real, preencha `MAX_HR` no `.env` e rode `scripts/relogio.sh`.

Não use a bioimpedância com marca-passo ou outro implante eletrônico, nem na gravidez. As medidas servem para acompanhar tendência, não para diagnóstico.
