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
- **Notificações** usam regras escolhidas por aplicação, uma frase opcional e o número de vibrações. Ativa tanto as regras no Kronaby como o acesso às notificações nas definições Android. O texto só é inspecionado para aplicações que tenham uma regra ativa e fica no telemóvel. Em **Alertas** podes seguir o Não incomodar do telemóvel, pedir **Lembrar até leres** (volta a vibrar de X em X minutos, até N vezes, enquanto a notificação estiver no telemóvel) e escolher **Vibração mais forte** (impulsos de 400 ms e as vibrações «fortes» da app oficial nos alertas do próprio relógio). Uma chamada a tocar volta a vibrar de 3 em 3 segundos (no máximo 90 s) até atenderes, recusares ou deixares de tocar; premir um botão do relógio cala-a, e a ação desse botão corre na mesma. O mosaico **Alertas no relógio** das Definições rápidas liga e desliga o reencaminhamento.
- **Parar alarme**, **Adiar alarme** e **Recusar chamada** atuam no telemóvel. Os dois primeiros carregam no botão da própria notificação do relógio de alarmes (precisam do acesso às notificações). «Recusar chamada» só termina uma chamada que está a tocar, nunca uma em curso, também com o telemóvel em vibrar ou em silêncio (precisa da permissão do estado do telefone); com uma mensagem, envia-a por SMS a quem ligou (o número fica só em memória enquanto toca).
- **Hora em Morse** vibra a hora com quatro algarismos; repetir o gesto para. **Macro** corre várias ações seguidas, com uma pausa entre elas. Cada ação tem um botão **Experimentar** que a corre uma vez sem a guardar.

## Mostradores, alarmes e lembrete

- **Relógio → Mostradores** lê os mostradores do relógio e deixa escolher o conteúdo de cada um, entre os que a escala desse mostrador permite: horas, hora mundial, data, dia da semana ou progresso de passos. A hora mundial usa uma cidade para todos os mostradores; volta a enviar depois de uma mudança de hora de verão. O mostrador principal regressa ao conteúdo escolhido depois de uma indicação temporária nos ponteiros.
- **Mostradores com dados do telemóvel**, nos relógios que aceitam ponteiros comandados (campo 4 do `cap`): temperatura, probabilidade de chuva, nascer e pôr do sol e índice UV (previsão da Open-Meteo, sem conta, para a localização aproximada do telemóvel ou uma cidade escolhida), progresso do dia ou do ano, fase da lua, próximo alarme do telemóvel, próximo evento da agenda e bateria do telemóvel. Cada mostrador só oferece o que a sua escala permite. A app calcula os valores a cada minuto e só escreve no relógio quando um ponteiro tem de mexer; sem dados, o ponteiro fica nas 12.
- **Relógio → Alarmes** guarda até 8 alarmes semanais na app. «Enviar para o relógio» substitui a lista do relógio pelos alarmes ligados. **Copiar o alarme do telemóvel** junta o próximo alarme do telemóvel (na próxima semana) como último da lista e volta a escrevê-lo quando muda; com ele, ficam até 7 alarmes da app. **Parar e adiar nos dois** liga os dois alarmes: parar ou adiar no relógio faz o mesmo no telemóvel; parar no telemóvel tira a vibração ao alarme que o relógio ainda está a tocar e devolve-a quando ele acaba (no máximo 150 s depois).
- As vibrações dos alertas do próprio relógio (`alert_assign`): em cada ligação, a app dá vibração ao alarme se não tiver nenhuma, e ao lembrete para te mexeres quando o tens ligado. Num Sekel configurado pela app oficial, a meta de passos não tinha vibração; a app deixa-a assim.
- **Lembrete para te mexeres** vibra após uma hora parado, entre as horas escolhidas.
- **Relógio e telemóvel**: «Vibrar quando perde o telemóvel» é um alerta do próprio relógio, só nos modelos que o anunciam (campo 27 do `cap`; o Sekel testado não tem). «Alarme se deixares o relógio» toca no telemóvel se a ligação cair e o relógio não voltar em 2 minutos, fora das horas de silêncio. «Encontrar relógio» faz o relógio vibrar até premires um botão, no máximo 2 minutos.
- **Funcionalidades que o relógio não tem** passam para o fim do seu grupo, com «Sem suporte» por baixo do título, o motivo e o interruptor bloqueado. Tocar mostra o motivo; no alerta de distância, o aviso traz «Ligar alarme» para o alarme do telemóvel. Quando um grupo inteiro não é suportado, o motivo aparece uma vez, por baixo do grupo. A app descobre-o na primeira ligação, pela lista de comandos do relógio e pelo `cap`, e guarda-o para esse relógio. «Esquecer a lista de comandos» volta a perguntar.
- **Lembretes** no separador Alertas: beber água e mexer (de X em X minutos entre duas horas; «mexer» fica de fora se o relógio contou passos nesse intervalo), badalada de hora a hora e bateria do telemóvel fraca. Ficam calados nas horas de silêncio e com o Não incomodar. Para virem à hora certa com o telemóvel a dormir, permite «Alarmes e lembretes» ao Kronaby.
- O relógio não deixa ler estes valores. A app oficial pode voltar a alterá-los se a usares.

## Vibração, ponteiros e automação

- **Vibrar relógio** aceita 1 a 9 impulsos, um padrão (`curta`, `longa`, `dupla`, `tripla`, `coracao`, `crescente`, `sos`, `forte`) ou milissegundos `ligado,desligado,ligado…` (número ímpar, até 17 valores, até 2000 ms). As regras de notificação aceitam o mesmo padrão.
- **Ponteiros:** apontar para duas marcas (0–59), cronómetro (horas = minutos, minutos = segundos), temporizador até 60 min com vibração forte no fim, dado de 2 a 12 faces e contador.
- **Mudar de perfil** por gesto: vazio passa ao seguinte; o relógio vibra tantas vezes quanto a posição do perfil.
- **Automação** (Relógio → Ferramentas): com a opção ativa, Tasker ou MacroDroid enviam um broadcast para o pacote `pt.ricardo.pulsowatch` com o extra `token`. Ações: `pt.ricardo.pulsowatch.VIBRATE` (`pattern`/`pulses`), `.SHOW` (`hour`, `minute`, `seconds`), `.PROFILE` (`name`), `.PADEL` (`command`, `slot`), `.TOOL` (`type`, `value`; também `find_watch`, `morse_time`, `alarm_stop`, `alarm_snooze`).
- **Widget** «Os gestos do perfil ativo» no ecrã principal: o perfil ativo e o que faz cada gesto.

## Dados e cópia de segurança

- A base de dados `pulso.db` guarda todas as definições (perfis, alertas, alarmes, mostradores, automação) e o histórico de passos e objetivos de cada relógio. As versões anteriores guardavam os passos noutro sítio. Essa informação passa para a base de dados no primeiro arranque.
- O Android inclui só esta base de dados na cópia automática para o Google Drive. A cópia é gratuita e não conta para o espaço do Drive. Corre uma vez por dia, com o telemóvel a carregar e ligado ao Wi‑Fi. Ao reinstalar ou ao mudar de telemóvel, as definições voltam a partir da base de dados. A cache de comandos do relógio e as reposições pendentes ficam de fora. Para fazer a cópia, o Android termina a app. A ligação ao relógio volta sozinha logo a seguir, tal como depois de o sistema fechar a app por falta de memória. Se o Android não a deixar voltar em segundo plano, a ligação regressa quando abres a app. Só «Desligar» a mantém desligada.
- Em **Atividade → Enviar para o Health Connect** (Android 14 ou mais recente), os passos dos últimos 7 dias vão para o Health Connect, um registo por dia; enviar outra vez substitui os mesmos dias.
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

Implementação própria a partir do comportamento público e das descrições do protocolo; várias funcionalidades seguem as descobertas documentadas pelo projeto [jonassjoh/kronaby](https://github.com/jonassjoh/kronaby) (estado da pilha, vibrações dos alertas, eventos do alarme, ponteiros comandados), sem copiar o seu código. [Descrição independente da API Kronaby](https://github.com/victorcrimea/kronaby) · [Observações do protocolo BLE](https://github.com/jonassjoh/kronaby/blob/main/docs/protocol.md) · [Bluetooth LE em segundo plano no Android](https://developer.android.com/develop/connectivity/bluetooth/ble/background)

Em **Ajustes → Padel → Libertar a coroa no Padel**, podes suspender o Temporizador de fábrica no toque simples quando o perfil ativo atribui uma ação de padel a esse gesto. Ativa apenas se essa for a função atual da coroa. O Kronaby volta a atribuí-la ao sair do perfil ou ao desligar dentro da app. Se a ligação cair durante a partida, mantém a reposição guardada para a próxima ligação.
