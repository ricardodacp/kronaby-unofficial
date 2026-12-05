# Kronaby Unofficial

App Android nativa para usar os botões de um relógio Kronaby como comandos. A app liga-se por Bluetooth LE, lê os gestos e executa as ações do perfil ativo no telemóvel. As definições, os perfis e o histórico de passos ficam numa base de dados SQLite no telemóvel. O Android copia-a para o teu Google Drive, de graça (ver [Dados e cópia de segurança](#dados-e-cópia-de-segurança)).

## Instalar e ligar

1. Instala `chronaby.apk` num telemóvel com Android 12 ou superior e Bluetooth LE. Se o Android pedir autorização para instalar a partir da app que abriu o APK, concede-a para essa instalação.
2. Abre o Kronaby, toca em **Ligar relógio** e autoriza **Dispositivos próximos**. Mantém o relógio perto, prime uma vez a coroa e seleciona o Kronaby na lista. Aceita o pedido de emparelhamento do Android se aparecer. Se já usas o relógio noutro telemóvel, segue os passos abaixo.
3. Aguarda a descoberta dos comandos do relógio. A notificação do Kronaby mantém a sessão Bluetooth ativa quando mudas de app. O botão **Desligar** na notificação termina-a.
4. Em **Controlos → Teste de botões**, ativa o teste e experimenta cada gesto. Este modo apresenta os eventos e suspende as ações. Termina o teste para usar o perfil ativo.
5. Se o relógio já ligou mas os botões laterais continuam a funcionar como comandos de música ou câmara, experimenta **Relógio → Ativar gestos no Kronaby**. Esta opção altera o modo dos dois botões laterais. Se os ponteiros continuarem a girar em modo de configuração, usa **Concluir configuração do relógio**.

A disponibilidade dos gestos, alarmes, vibração e mostrador depende do modelo e do firmware. O Kronaby descobre o mapa de comandos durante a ligação. Cada sessão usa um relógio.

### Alternar entre dois telemóveis

1. Com o relógio ligado no telemóvel atual, abre **Ajustes → Manutenção → Mudar de telemóvel** e confirma **Libertar relógio**. Esta opção pede ao relógio que esqueça o emparelhamento atual e desativa a ligação automática neste telemóvel. Os perfis e o histórico ficam guardados na app.
2. Se o relógio ainda estiver guardado nas definições Bluetooth de algum dos telemóveis, escolhe **Esquecer** para remover o emparelhamento antigo.
3. No outro telemóvel, abre o Kronaby, toca em **Ligar relógio** e prime a coroa para emparelhar. Para voltar ao primeiro, repete os passos na ordem inversa.

## Usar o perfil Padel

1. No marcador Android, adiciona um dispositivo do tipo **Pela rede Wi‑Fi**. Seleciona **A minha equipa** para que o comando `ponto` marque para o teu par. Guarda o comando.
2. O perfil **Padel** vem preparado para o comando 1. Se o marcador te atribuiu outro número, no Kronaby abre **Perfis → Criar perfil Padel** e escolhe esse número.
3. No Kronaby, ativa o perfil **Padel**. No marcador, abre uma partida de teste e escolhe quem serve primeiro.

| Gesto | Ação |
| --- | --- |
| Toque no botão de cima | Ponto para nós |
| Toque no botão de baixo | Ponto para eles |
| Pressão longa no botão de baixo | Desfazer o último ponto |
| Toque na coroa | Resultado nos ponteiros |
| Pressão muito longa na coroa | Mudar de perfil |

Depois de cada ponto o relógio vibra 1× (nós), 2× (eles) ou uma vez longa (desfazer). Os ponteiros mostram os pontos durante 6 s: horas = nós, minutos = eles, nas marcas 15, 30, 40 e 50 (vantagem). Num jogo a 0-0 mostram os jogos do set (cada hora = 1 jogo). Ponto recusado pelo marcador: uma vibração longa. Sem resposta: SOS. Os perfis Padel antigos com pedidos HTTP ao marcador são convertidos automaticamente.

As duas aplicações correm no mesmo Android. Os três pedidos usam `127.0.0.1:8080`, por isso o comando funciona sem internet ou hotspot. Em **Relógio → Testar marcador de padel**, o Kronaby lê o estado atual sem marcar um ponto. Enquanto jogas, mantém o marcador aberto numa partida e o Kronaby ligado ao relógio. O indicador de estado e o resultado da última ação aparecem em **Controlos**.

## Outras ações

Em **Perfis** podes criar, editar, duplicar e mudar o perfil ativo. O editor associa ações aos botões de cima, de baixo e à coroa. Inclui os gestos simples, múltiplos e longos registados pelo firmware. O perfil **Dia a dia** traz atalhos para música e para encontrar o telemóvel.

- **HTTP** envia um `GET` quando escreves só o URL. Para outro método, usa `MÉTODO URL` na primeira linha, opcionalmente `Authorization: ...` na segunda e JSON nas linhas seguintes. HTTP simples é reservado a IPs locais. Para restantes destinos usa HTTPS.
- **Home Assistant** recebe o endereço completo `https://…/api/services/domínio/serviço`, o token e o corpo JSON em linhas separadas.
- **MQTT** recebe `mqtts://servidor:porta/tópico` na primeira linha e a mensagem nas seguintes. `mqtt://` destina-se a endereços locais. Coloca credenciais no URL apenas com TLS.
- **IFTTT** recebe o URL HTTPS do webhook e, opcionalmente, JSON nas linhas seguintes.
- **Tasker e outras apps Android** recebem o broadcast personalizado. Na configuração escreve o nome da ação e, opcionalmente, o pacote de destino separado por um espaço. São enviados os extras inteiros `button` e `gesture`. A ação de apresentação envia `pt.ricardo.pulsowatch.SLIDE` com `direction` para o pacote indicado. Precisa de uma app recetora no Android.
- **Música, encontrar telemóvel, não incomodar, câmara e lanterna** usam as funções do Android. A câmara pode abrir através de uma notificação quando o Kronaby está em segundo plano. O modo Não incomodar e a lanterna requerem as permissões correspondentes.
- **Ponteiros** podem mostrar temporariamente a bateria do telemóvel, um valor ou um temporizador. A escala vai das 12 às 10. A app também oferece calibração, sincronização da hora, alarme, meta de passos e configuração de silêncio nos relógios que anunciam esses comandos. A programação de um alarme simples substitui a lista de alarmes do relógio.
- **Notificações** usam regras escolhidas por aplicação, uma frase opcional e o número de vibrações. Ativa tanto as regras no Kronaby como o acesso às notificações nas definições Android. O texto só é inspecionado para aplicações que tenham uma regra ativa e fica no telemóvel.

## Mostradores, alarmes e lembrete

- **Relógio → Mostradores** lê os mostradores do relógio e deixa escolher o conteúdo de cada um, entre os que a escala desse mostrador permite: horas, hora mundial, data, dia da semana ou progresso de passos. A hora mundial usa uma cidade para todos os mostradores; volta a enviar depois de uma mudança de hora de verão. O mostrador principal regressa ao conteúdo escolhido depois de uma indicação temporária nos ponteiros.
- **Relógio → Alarmes** guarda até 8 alarmes semanais na app. «Enviar para o relógio» substitui a lista do relógio pelos alarmes ligados.
- **Lembrete para te mexeres** vibra após uma hora parado, entre as horas escolhidas.
- O relógio não deixa ler estes valores. A app oficial pode voltar a alterá-los se a usares.

## Vibração, ponteiros e automação

- **Vibrar relógio** aceita 1 a 9 impulsos, um padrão (`curta`, `longa`, `dupla`, `tripla`, `coracao`, `crescente`, `sos`, `forte`) ou milissegundos `ligado,desligado,ligado…` (número ímpar, até 17 valores, até 2000 ms). As regras de notificação aceitam o mesmo padrão.
- **Ponteiros:** apontar para duas marcas (0–59), cronómetro (horas = minutos, minutos = segundos), temporizador até 60 min com vibração forte no fim, dado de 2 a 12 faces e contador.
- **Mudar de perfil** por gesto: vazio passa ao seguinte; o relógio vibra tantas vezes quanto a posição do perfil.
- **Automação** (Relógio → Ferramentas): com a opção ativa, Tasker ou MacroDroid enviam um broadcast para o pacote `pt.ricardo.pulsowatch` com o extra `token`. Ações: `pt.ricardo.pulsowatch.VIBRATE` (`pattern`/`pulses`), `.SHOW` (`hour`, `minute`, `seconds`), `.PROFILE` (`name`), `.PADEL` (`command`, `slot`), `.TOOL` (`type`, `value`).

## Dados e cópia de segurança

- A base de dados `pulso.db` guarda todas as definições (perfis, alertas, alarmes, mostradores, automação) e o histórico de passos e objetivos de cada relógio. As versões anteriores guardavam os passos noutro sítio. Essa informação passa para a base de dados no primeiro arranque.
- O Android inclui só esta base de dados na cópia automática para o Google Drive. A cópia é gratuita e não conta para o espaço do Drive. Corre uma vez por dia, com o telemóvel a carregar e ligado ao Wi‑Fi. Ao reinstalar ou ao mudar de telemóvel, as definições voltam a partir da base de dados. A cache de comandos do relógio e as reposições pendentes ficam de fora.
- Em **Ajustes → Dados e cópia** vês quantas definições e dias de passos estão guardados. Para forçar uma cópia por USB: `adb shell bmgr backupnow pt.ricardo.pulsowatch`.
- No ecrã inicial aparecem a pilha do relógio, a ligação e os passos de hoje. O estado da pilha é o que o próprio relógio indica logo a seguir a ligar, no evento `error`: 22 normal, 6 fraca, 5 crítica (descoberto pelo projeto [jonassjoh/kronaby](https://github.com/jonassjoh/kronaby)). Não há percentagem. Quando a pilha passa a fraca ou a crítica, a app avisa uma vez com uma notificação. O comando `vbat` responde com milivolts numa escala desconhecida (cerca de 2,44 V com uma pilha de 2 meses), por isso não é usado.

## Compilar noutro computador

Instala JDK 17 ou superior, o SDK Android com a plataforma 36 e Build Tools 36.0.0 ou mais recente. Define `ANDROID_HOME` para o SDK ou cria `local.properties` com `sdk.dir=/caminho/para/o/sdk`. A primeira compilação descarrega o Gradle e as dependências de compilação.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

No Windows, usa `gradlew.bat` se estiver disponível ou abre o projeto no Android Studio e seleciona **Run**. Em Linux ou macOS, pode ser necessário executar `chmod +x gradlew` após descompactar. O APK fica em `app/build/outputs/apk/debug/app-debug.apk`. Para instalar por USB com depuração ativa, usa `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

O APK incluído tem uma assinatura de depuração. Compilações de outro computador podem usar uma assinatura diferente, caso em que o Android pede uma desinstalação antes de instalar. Uma desinstalação apaga os dados locais. Se a cópia do Google estiver ligada, o Android repõe-os ao reinstalar com a mesma assinatura.

## Referências

Implementação própria a partir do comportamento público e das descrições do protocolo. [Descrição independente da API Kronaby](https://github.com/victorcrimea/kronaby) · [Observações do protocolo BLE](https://github.com/jonassjoh/kronaby/blob/main/docs/protocol.md) · [Bluetooth LE em segundo plano no Android](https://developer.android.com/develop/connectivity/bluetooth/ble/background)

Em **Ajustes → Padel → Libertar a coroa no Padel**, podes suspender o Temporizador de fábrica no toque simples quando o perfil ativo atribui uma ação de padel a esse gesto. Ativa apenas se essa for a função atual da coroa. O Kronaby volta a atribuí-la ao sair do perfil ou ao desligar dentro da app. Se a ligação cair durante a partida, mantém a reposição guardada para a próxima ligação.
