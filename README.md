# Onde Estaquei? (App para Wear OS)


Este é um aplicativo simples e prático para Wear OS, construído com Kotlin e Jetpack Compose. O objetivo principal do app é ajudar o usuário a salvar a localização GPS de onde estacionou o carro e, posteriormente, guiá-lo de volta usando a bússola e os sensores do relógio.

## Telas Principais

O app é composto por duas telas principais, desenhadas para interação rápida:

#### Tela de Salvar 
Tela inicial com um botão para salvar a localização.

#### Tela de Navegação
Tela de bússola que mostra a distância e a direção.

## Funcionalidades

- Salvar Localização: Com um único toque, salva a localização GPS atual do usuário.

- Navegação por Bússola: Exibe uma seta direcional que aponta para o local salvo, girando com base na orientação do pulso do usuário.

- Distância em Tempo Real: Mostra a distância em metros até o local salvo, atualizada em tempo real.

- Persistência de Dados: A localização salva é armazenada no dispositivo (usando DataStore) e persiste mesmo se o app for fechado.

- UI Otimizada para Wear OS: Interface limpa, com componentes grandes e fáceis de ler, utilizando o Scaffold, Chip e Button do Jetpack Compose para Wear OS.

## Tecnologias Utilizadas

- Este projeto foi construído inteiramente em Kotlin e utiliza as seguintes bibliotecas:

- Jetpack Compose for Wear OS: (androidx.wear.compose.material) Para construir toda a interface de usuário de forma declarativa.

- ViewModel: (androidx.lifecycle.viewmodel-compose) Para gerenciar o estado da UI e lidar com a lógica de negócios, sobrevivendo a mudanças de configuração.

- Preferences DataStore: (androidx.datastore:datastore-preferences) Para salvar e ler de forma assíncrona a latitude e longitude.

- Google Play Services (Location): (com.google.android.gms:play-services-location) Para obter atualizações de localização GPS de alta precisão (FusedLocationProviderClient).

- Sensores do Dispositivo: (SensorManager) Para acessar o vetor de rotação do relógio (TYPE_ROTATION_VECTOR) e obter a direção (bússola) para a qual o usuário está olhando.



## Como Usar

1. Abra o aplicativo.

2. o estacionar, toque no botão "Estacionei Aqui".

3. O aplicativo solicitará permissão de GPS (se ainda não tiver). Permita.

4. A localização será salva e a tela mudará para o modo de navegação.

5. Quando quiser voltar ao carro, abra o app. A tela de navegação mostrará a distância e uma seta.

6. Siga a seta. Gire seu pulso e seu corpo até que a seta aponte para cima.

7. Ao encontrar o carro, toque no botão "Limpar".

## Como Testar

Testar este app requer a simulação de GPS e sensores, que pode ser feita de duas formas:

1. No Emulador do Android Studio

2. Execute o aplicativo no emulador Wear OS.

3. Na barra de ferramentas do emulador, clique nos três pontos (...) para abrir os Controles Estendidos.

4. Vá para a aba Location (Localização).

5. Defina um local no mapa (Local 1) e clique em "Set Location".

6. No app, toque em "Estacionei Aqui" para salvar o Local 1.

7. De volta aos Controles Estendidos, mova o pino no mapa para um local diferente (Local 2).

8. Observe o app: a distância deve ser atualizada e a seta deve apontar na direção do Local 1.

(Opcional) Vá para a aba Virtual Sensors -> Device Pose e mova o slider Azimuth para simular a rotação do relógio. A seta no app deve girar de acordo.

