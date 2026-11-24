# Rastreador de Trajeto — planejamento do projeto

Nov 12, 2026 · @Luan

## Escopo

O app grava os pontos de GPS de uma pessoa enquanto ela anda, mesmo com o app fechado, usando um **Foreground Service** do tipo `location`. Uma segunda tela desenha esse caminho no mapa com uma `Polyline` do OSMDroid.

**Enunciado:** "Escrever um app que permita monitorar o trajeto que uma pessoa faz mesmo com o aplicativo 'fechado', usando Foreground Service. O aplicativo deve ter uma outra tela que deve mostrar o mapa e o caminho percorrido pela pessoa."

### Requisitos

| # | Requisito | Origem |
| --- | --- | --- |
| R1 | Botão para **iniciar** o rastreamento: inicia o Foreground Service | Enunciado |
| R2 | Enquanto rastreia, mostrar uma **notificação** fixa (obrigatória no Foreground Service) | Enunciado + slide "Foreground Services" |
| R3 | Continuar gravando os pontos com o app **fechado** (Activity destruída, app removido da tela de recentes) | Enunciado |
| R4 | Botão para **parar** o rastreamento: para o Service e remove a notificação | Slide "Parar um Foreground Service" |
| R5 | **Outra tela** com o mapa e o **caminho percorrido** | Enunciado |
| R6 | O caminho continua salvo depois de fechar o app, para ser visto ao reabrir | Necessário para R3 e R5 |
| R7 | Pedir as permissões de localização e de notificação antes de iniciar | Slide de Permissões + `ProjetoServicos` |
| R8 | Arquitetura **MVVM** com ViewModel e LiveData | Pedido + trabalhos anteriores |

### Extras simples (se sobrar tempo)

- Na tela de controle: quantidade de pontos, distância total e horário de início.
- Botão **Limpar trajeto** para começar um caminho novo.
- Tocar na notificação abre o app.

### Fora do escopo

- Histórico de vários trajetos (o app guarda **um** trajeto por vez).
- Rota calculada pelo `RoadManager` do OSMBonusPack: ele calcula o caminho entre dois pontos pelas ruas, e aqui o caminho é o que a pessoa realmente andou.
- Permissão de localização em segundo plano (`ACCESS_BACKGROUND_LOCATION`): não é necessária, porque o Foreground Service é iniciado com o app aberto (veja a seção de Permissões).

## O padrão a seguir (slides e trabalhos)

Tudo o que o app usa já apareceu em aula. O Service segue o `MeuServico` do `ProjetoServicos` quase linha a linha; a localização, o mapa e o MVVM vêm do Guia Turístico.

### Do slide de Services e do `ProjetoServicos`

| Conceito | Como aparece no material | Como o app usa |
| --- | --- | --- |
| Classe que estende `Service` | `MeuServico extends Service` | `RastreamentoService extends Service` |
| `onCreate()` | Roda uma vez, antes do `onStartCommand` | Pega o `FusedLocationProviderClient` e o repositório |
| `onStartCommand()` | Inicia o trabalho, cria o canal e chama `ServiceCompat.startForeground(...)` | Cria o canal, mostra a notificação e liga o GPS |
| `onDestroy()` | `rodando = false`, para o executor | Desliga o GPS (`removeLocationUpdates`) e marca "parado" |
| `onBind()` | Devolve o `MeuBinder` | Devolve `null`: as telas não precisam se ligar ao Service (veja abaixo) |
| Iniciar | `startForegroundService(intent)` na Activity | Igual, no clique de "Iniciar" |
| Parar | `stopService(intent)` | Igual, no clique de "Parar" |
| Promover a primeiro plano | `ServiceCompat.startForeground(this, ID, notificacao, tipo)` | Tipo `FOREGROUND_SERVICE_TYPE_LOCATION` (no projeto do professor era `SPECIAL_USE`) |
| Canal e notificação | `criarCanal()` + `NotificationCompat.Builder` | Os mesmos dois métodos, com o texto "Rastreando seu trajeto" |
| Manifest | `<service android:foregroundServiceType="specialUse">` + `FOREGROUND_SERVICE_SPECIAL_USE` | `foregroundServiceType="location"` + `FOREGROUND_SERVICE_LOCATION` |
| Notificação no Android 13+ | `requestPermissions(POST_NOTIFICATIONS)` | Pedido junto com a localização |
| Retorno do `onStartCommand` | `START_NOT_STICKY` | Igual (motivo na seção do Service) |
| "Um service roda na main thread" | Trabalho demorado vai para outra thread (o `executor`) | O GPS já é assíncrono; só a gravação do JSON vai para o `executor` do repositório |

### Bound Service: por que não usar aqui

No `ProjetoServicos`, a Activity se liga ao Service (`bindService`) e, numa `Thread` com `sleep(1000)`, pergunta o número a cada segundo. Aqui isso não é necessário: o Service grava cada ponto no **repositório**, e as telas observam o **LiveData** do repositório, como no Guia Turístico. Isso tem três vantagens:

- Não há thread perguntando de segundo em segundo: a tela é avisada quando chega um ponto.
- Quando o app é reaberto, a tela só observa o repositório, sem precisar se religar ao Service.
- É MVVM: a tela não conversa com o Service, só com o ViewModel.

Se o professor perguntar, a resposta é: "usei o Started Service, porque o rastreamento precisa continuar sem nenhuma tela ligada a ele. O Bound Service morre quando todos os clientes se desligam."

### Dos trabalhos anteriores (Guia Turístico)

- **Pacote** `br.edu.ifto...`, não `com.example` (exigência do slide do OSMBonusPack).
- **Mapa:** OSMDroid + OSMBonusPack, mesmas dependências do MeuMapa. O caminho é uma `Polyline`, que está na lista de overlays do slide (Marker, Polyline, Polygon).
- **Localização:** `FusedLocationProviderClient` + `LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, ...)`, igual ao `CameraFragment`.
- **Permissões:** `checkSelfPermission` → `shouldShowRequestPermissionRationale` → `requestPermissions` → `onRequestPermissionsResult`.
- **MVVM:** repositório singleton com JSON (`org.json`) + `AndroidViewModel` + LiveData.
- **Navegação:** uma `MainActivity` com Toolbar, `BottomNavigationView` e `NavHostFragment`.

## Arquitetura MVVM

O Service fica fora das camadas de tela: ele só escreve no repositório, e as telas só leem do repositório pelos ViewModels. É isso que deixa o rastreamento funcionar sem nenhuma tela aberta.

&#91;embedded content: arquitetura MVVM com o Foreground Service · 2 telas, 2 ViewModels, 1 repositório\]

As setas "chama" e "observa LiveData" entre telas e ViewModels são as mesmas do Guia Turístico. A seta tracejada é o único contato da tela com o Service: um `Intent` para iniciar (`startForegroundService`) e outro para parar (`stopService`). Depois disso, o Service vive por conta própria e entrega cada ponto ao repositório com `adicionarPonto()`.

| Camada | Classes | Pode fazer | Não faz |
| --- | --- | --- | --- |
| View | `MainActivity`, `RastreamentoFragment`, `MapaFragment` | Botões, permissões, iniciar e parar o Service, desenhar o mapa | Calcular distância, ler ou gravar arquivo |
| ViewModel | `RastreamentoViewModel`, `MapaViewModel` | Repassar o LiveData, calcular a distância total, guardar zoom e posição do mapa | Mexer em `View`, iniciar o Service |
| Model | `PontoTrajeto`, `TrajetoRepositorio` | Guardar os pontos, avisar pelo LiveData, gravar o JSON | Saber de tela ou de Service |
| Service | `RastreamentoService` | Notificação, GPS, chamar `adicionarPonto()` | Falar com tela ou ViewModel |

## Estrutura de pacotes e arquivos

O projeto tem 7 classes Java em 5 pacotes. O pacote `servico` é o único novo em relação ao Guia Turístico.

```text
br.edu.ifto.rastreador
├── model
│   └── PontoTrajeto.java            latitude, longitude, dataHora
├── repositorio
│   └── TrajetoRepositorio.java      singleton, lista + LiveData + JSON
├── servico
│   └── RastreamentoService.java     Foreground Service: GPS + notificação
├── viewmodel
│   ├── RastreamentoViewModel.java   estado, pontos, distância
│   └── MapaViewModel.java           pontos + posição e zoom do mapa
└── view
    ├── MainActivity.java            Toolbar + BottomNavigation + NavHost
    ├── RastreamentoFragment.java    iniciar / parar / limpar + permissões
    └── MapaFragment.java            mapa + Polyline do caminho
```

```text
res
├── layout
│   ├── activity_main.xml
│   ├── fragment_rastreamento.xml
│   └── fragment_mapa.xml
├── menu
│   └── menu_navegacao_inferior.xml   abas: Rastrear | Mapa
├── navigation
│   └── grafico_navegacao.xml         rastreamentoFragment (inicial), mapaFragment
├── drawable                          ícones da notificação, abas e marcadores
└── values                            strings.xml, colors.xml, themes.xml
```

A base do projeto pode ser copiada do Guia Turístico: `settings.gradle.kts` com o repositório do OSMBonusPack, `app/libs/osmbonuspack_6.9.0.aar`, tema `NoActionBar` e a `MainActivity` com o menu inferior.

## Model e repositório

O trajeto é uma lista de pontos de GPS em ordem de tempo. O repositório é o mesmo modelo do Guia Turístico: singleton, lista em memória, LiveData para avisar as telas e um arquivo JSON para não perder nada quando o app fecha.

### `PontoTrajeto` (model)

| Campo | Tipo | Para quê |
| --- | --- | --- |
| `latitude`, `longitude` | double | Onde a pessoa estava |
| `dataHora` | long (ms) | Quando o ponto foi gravado; serve para ordenar e mostrar o horário de início |

Um método, igual ao `distanciaAte` do Guia: `distanciaAte(PontoTrajeto outro)`, usando `Location.distanceBetween`. Ele soma a distância total do caminho.

### `TrajetoRepositorio` (singleton)

**Campos:**

- `lista` (`List<PontoTrajeto>`): os pontos em memória, só o repositório mexe.
- `pontos` (`MutableLiveData<List<PontoTrajeto>>`): publica uma cópia da lista a cada ponto novo.
- `rastreando` (`MutableLiveData<Boolean>`): o Service liga e desliga. As telas usam para mostrar "Rastreando" ou "Parado" e habilitar os botões certos.
- `arquivo`: `new File(context.getFilesDir(), "trajeto.json")`.
- `executor` (`newSingleThreadExecutor`) + `Handler` da thread principal, como no Guia.

**Métodos:**

| Método | Quem chama | O que faz |
| --- | --- | --- |
| `getInstancia(context)` | Service e ViewModels | Cria só na primeira vez (`synchronized`, `getApplicationContext()`) |
| `getPontos()` | ViewModels | Devolve o LiveData dos pontos |
| `getRastreando()` | ViewModels | Devolve o LiveData do estado |
| `adicionarPonto(lat, lng)` | **Service**, a cada localização | Cria o `PontoTrajeto` com a hora atual, adiciona na lista e chama `publicarESalvar()` |
| `iniciarNovoTrajeto()` | Service, no `onStartCommand` | Limpa a lista, salva, e marca `rastreando = true` |
| `definirRastreando(boolean)` | Service, no `onDestroy` | Marca `rastreando = false` |
| `limparTrajeto()` | RastreamentoViewModel (botão Limpar) | Apaga os pontos e salva a lista vazia |
| `carregarDoArquivo()` | Construtor | Lê o JSON no `executor` e publica na thread principal |
| `publicarESalvar()` | Os métodos acima | `setValue` da cópia + monta o JSON + grava no `executor` |
| `lerArquivo()` / `paraJson()` | Internos | Conversão JSON ↔ lista com `JSONArray` e `JSONObject` |

**Por que o Service pode chamar `setValue` direto:** o `LocationListener` é registrado com `Looper.getMainLooper()`, então cada localização já chega na thread principal. Se algum dia vier de outra thread, troque por `postValue`.

**Formato do arquivo `trajeto.json`:**

```json
[
  { "latitude": -10.18444, "longitude": -48.33361, "dataHora": 1794500000000 },
  { "latitude": -10.18452, "longitude": -48.33340, "dataHora": 1794500005000 }
]
```

**Decisão:** "Iniciar" sempre começa um trajeto **novo** (apaga o anterior). Isso evita que a linha do mapa ligue o fim de uma caminhada antiga ao começo da nova. O último trajeto continua visível no mapa até iniciar outro ou apertar "Limpar".

## O Foreground Service (`RastreamentoService`)

O Service é quem mantém o rastreamento vivo com o app fechado. Ele mostra a notificação, recebe as localizações do GPS e entrega cada uma ao repositório. Ele não tem tela e não conversa com nenhum Fragment.

### Ciclo de vida, método a método

| Método | Quando roda | O que faz |
| --- | --- | --- |
| `onCreate()` | Uma vez, quando o Service nasce | Pega o repositório (`getInstancia(this)`) e o `FusedLocationProviderClient` |
| `onStartCommand(intent, flags, startId)` | A cada `startForegroundService(...)` | 1) confere a permissão de localização (sem ela, `stopSelf()` e sai, como no exemplo do slide); 2) `criarCanal()`; 3) `ServiceCompat.startForeground(...)` com a notificação; 4) se ainda não estava rastreando, `repositorio.iniciarNovoTrajeto()` e `iniciarGps()`; 5) `return START_NOT_STICKY` |
| `iniciarGps()` | Dentro do `onStartCommand` | `LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000)` + `setMinUpdateDistanceMeters(5)` e `requestLocationUpdates(request, ouvinte, Looper.getMainLooper())` |
| `ouvinte` (`LocationListener`) | A cada localização nova | `repositorio.adicionarPonto(location.getLatitude(), location.getLongitude())` |
| `onBind(intent)` | Se alguém chamar `bindService` | `return null`: o Service não é vinculado |
| `onDestroy()` | Depois do `stopService(...)` | `removeLocationUpdates(ouvinte)` e `repositorio.definirRastreando(false)`. A notificação some sozinha |
| `criarCanal()` | Antes de notificar | Igual ao do professor: `NotificationChannel("canalrastreamento", "Rastreamento", importancia)` |
| `criarNotificacao()` | Antes do `startForeground` | `NotificationCompat.Builder`: ícone, título "Rastreando trajeto", texto "Seu caminho está sendo gravado", `setOngoing(true)`. Extra: `setContentIntent` com um `PendingIntent` (`FLAG_IMMUTABLE`) que abre a `MainActivity` |

### Esqueleto

```java
public class RastreamentoService extends Service {

    private static final int NOTIFICATION_ID = 10;          // não pode ser 0
    private static final String CANAL_ID = "canalrastreamento";

    private TrajetoRepositorio repositorio;
    private FusedLocationProviderClient fusedLocationClient;

    private final LocationListener ouvinte = location ->
            repositorio.adicionarPonto(location.getLatitude(), location.getLongitude());

    @Override
    public void onCreate() {
        repositorio = TrajetoRepositorio.getInstancia(this);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            stopSelf();
            return START_NOT_STICKY;
        }
        criarCanal();
        ServiceCompat.startForeground(this, NOTIFICATION_ID, criarNotificacao(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);

        if (!Boolean.TRUE.equals(repositorio.getRastreando().getValue())) {
            repositorio.iniciarNovoTrajeto();
            iniciarGps();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        fusedLocationClient.removeLocationUpdates(ouvinte);
        repositorio.definirRastreando(false);
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    // iniciarGps(), criarCanal(), criarNotificacao() ...
}
```

### Decisões e porquês

- **`startForeground` logo no começo do `onStartCommand`.** O Android dá poucos segundos depois do `startForegroundService(...)` para o Service se promover. Se demorar, o app fecha com erro.
- **Não precisa de thread própria.** O slide diz que o Service roda na main thread e que trabalho demorado vai para outra thread. Aqui o trabalho demorado é esperar o GPS, e o `FusedLocationProviderClient` já entrega as localizações de forma assíncrona. A única parte lenta é gravar o JSON, e o repositório já faz isso no `executor`.
- **`START_NOT_STICKY`, como o professor.** Se o sistema matar o Service, ele não é recriado sozinho. O `START_STICKY` o recriaria em segundo plano, sem o app aberto, e o Android recente pode recusar iniciar localização em primeiro plano nesse momento. Para um trabalho de aula, o comportamento previsível vale mais.
- **`if (!rastreando)`:** se o usuário apertar "Iniciar" duas vezes, o `onStartCommand` roda de novo, mas o trajeto não é apagado e o GPS não é ligado em dobro.
- **`setMinUpdateDistanceMeters(5)`:** parado, o GPS "tremula" alguns metros. Isso evita gravar dezenas de pontos no mesmo lugar e deixar a linha cheia de rabiscos.
- **"App fechado":** quando a pessoa tira o app da tela de recentes, a Activity é destruída, mas o processo continua vivo por causa do Foreground Service. O GPS continua chamando o `ouvinte`, e o repositório segue gravando.

## ViewModels

São dois, um por tela, ambos `AndroidViewModel` (o repositório precisa de `Context`) e criados com `new ViewModelProvider(this)`, no escopo do próprio Fragment. Desta vez as telas não precisam dividir nada além dos pontos, e os pontos já vêm do repositório singleton.

### `RastreamentoViewModel`

| Membro | Tipo | O que é |
| --- | --- | --- |
| `getRastreando()` | `LiveData<Boolean>` | Repassa o do repositório. A tela troca o status e habilita "Iniciar" ou "Parar" |
| `getPontos()` | `LiveData<List<PontoTrajeto>>` | Repassa o do repositório. A tela mostra a quantidade e o horário do primeiro ponto |
| `getDistanciaTotal()` | `LiveData<Float>` (`MediatorLiveData`) | Observa os pontos e soma `distanciaAte` entre cada ponto e o seguinte. É a regra de negócio desta tela |
| `limparTrajeto()` | método | Chama `repositorio.limparTrajeto()` |

**Quem inicia e para o Service é o Fragment, não o ViewModel.** Iniciar o Service depende das permissões, que só a tela pode pedir, e o ViewModel não deve chamar componentes do Android. É a mesma divisão do Guia Turístico: a tela cuida de permissão, sensor e componentes; o ViewModel cuida dos dados e das regras.

### `MapaViewModel`

| Membro | Tipo | O que é |
| --- | --- | --- |
| `getPontos()` | `LiveData<List<PontoTrajeto>>` | Repassa o do repositório. O mapa redesenha a linha a cada ponto novo |
| `getRastreando()` | `LiveData<Boolean>` | Para o mapa mostrar "ao vivo" enquanto grava |
| `salvarPosicaoDoMapa(lat, lng, zoom)` / `getCentro...()` / `getZoom()` | métodos | Igual ao Guia: o mapa volta no mesmo lugar ao trocar de aba |
| `jaCentralizou` / `setJaCentralizou()` | boolean | Na primeira vez que há pontos, o mapa enquadra o caminho; depois respeita o zoom e a posição que o usuário escolheu |

### Por que o MVVM continua de pé com um Service no meio

O Service é tratado como mais uma "fonte" de dados, no mesmo lugar do GPS: ele **escreve no repositório**. Os ViewModels **leem do repositório**. Nenhum dos dois conhece o outro, e a tela não conhece o Service, só o inicia e o para pelo `Intent`.

## Views (telas)

Uma Activity e dois Fragments: a aba **Rastrear** controla o Service, e a aba **Mapa** é a "outra tela" do enunciado.

### `MainActivity`

Igual à do Guia Turístico: Toolbar, `BottomNavigationView` (abas Rastrear e Mapa) e `NavHostFragment` com o `grafico_navegacao.xml`. O clique das abas usa `NavOptions` (`setLaunchSingleTop` + `setPopUpTo`), como no Guia, para não travar o MapView.

### `RastreamentoFragment` (tela inicial)

**Layout (`fragment_rastreamento.xml`), de cima para baixo:**

1. Cartão de status: "Rastreando" (verde) ou "Parado" (cinza).
2. Três textos: quantidade de pontos, distância total e horário de início.
3. Botões **Iniciar rastreamento** e **Parar rastreamento** (só um habilitado por vez).
4. Botão **Limpar trajeto** (habilitado só quando parado).
5. Um aviso curto: "Pode fechar o app; o trajeto continua sendo gravado."

| Método | O que faz |
| --- | --- |
| `onViewCreated()` | Pega o `RastreamentoViewModel` e observa `getRastreando()`, `getPontos()` e `getDistanciaTotal()`. Liga os três botões |
| `aoClicarEmIniciar()` | Tem as permissões? `iniciarServico()`. Senão, `pedirPermissoes()` |
| `iniciarServico()` | `Intent i = new Intent(requireContext(), RastreamentoService.class)` + `ContextCompat.startForegroundService(requireContext(), i)` |
| `pararServico()` | `requireContext().stopService(new Intent(requireContext(), RastreamentoService.class))` |
| `temPermissoes()` / `pedirPermissoes()` / `onRequestPermissionsResult()` | Padrão do slide de Permissões. Localização é obrigatória; a de notificação é pedida junto (só no Android 13+) |
| `atualizarStatus(rastreando)` | Troca cor e texto do cartão e habilita os botões certos |
| `mostrarResumo(pontos, distancia)` | "42 pontos", "1,3 km", "Início: 14:05" |

### `MapaFragment` (a outra tela)

**Layout (`fragment_mapa.xml`):** o `MapView` ocupa tudo; por cima, um cartão com o resumo ("Gravando ao vivo • 1,3 km" ou "Trajeto parado • 1,3 km") e um botão pequeno "Enquadrar caminho".

| Método | O que faz |
| --- | --- |
| `onCreateView()` | `Configuration.getInstance().setUserAgentValue(...)` antes de inflar (slide do OSMBonusPack) |
| `onViewCreated()` | Pega o `MapaViewModel`, chama `configurarMapa()` e observa `getPontos()` → `desenharTrajeto()` |
| `configurarMapa()` | Zoom com dois dedos, centro e zoom guardados no ViewModel, e cria **uma** `Polyline` e dois `Marker` (início e posição atual) |
| `desenharTrajeto(pontos)` | Converte cada `PontoTrajeto` em `GeoPoint`, faz `linha.setPoints(lista)`, move o marcador de início para o primeiro ponto e o de posição atual para o último, e chama `mapView.invalidate()` |
| `enquadrarCaminho()` | `mapView.zoomToBoundingBox(BoundingBox.fromGeoPoints(lista), true, 64)` para o caminho inteiro caber na tela |
| `onResume()` / `onPause()` / `onDestroyView()` | `mapView.onResume()`, `onPause()` (salva centro e zoom no ViewModel) e `onDetach()`, exigências do OSMDroid |

**A Polyline**, do jeito do slide (overlays: Marker, Polyline, Polygon):

```java
linha = new Polyline(mapView);
linha.getOutlinePaint().setColor(ContextCompat.getColor(requireContext(), R.color.trajeto));
linha.getOutlinePaint().setStrokeWidth(10f);
mapView.getOverlays().add(linha);

// a cada atualização da lista:
List<GeoPoint> geoPontos = new ArrayList<>();
for (PontoTrajeto p : pontos)
    geoPontos.add(new GeoPoint(p.getLatitude(), p.getLongitude()));
linha.setPoints(geoPontos);
mapView.invalidate();
```

**Por que uma única Polyline atualizada, e não uma nova a cada ponto:** recriar overlays a cada 3 segundos deixaria o mapa lento. Com uma só, o `setPoints` troca os pontos e o `invalidate()` redesenha.

**O mapa é "ao vivo":** com o mapa aberto e o Service gravando, cada ponto novo chega pelo LiveData e a linha cresce sozinha na tela.

## Permissões, Manifest e dependências

São 6 permissões no Manifest, mas o usuário só é perguntado sobre duas: localização e notificações. As outras são concedidas automaticamente na instalação.

| Permissão | Pergunta ao usuário? | Para quê |
| --- | --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Não | Baixar os pedaços do mapa (OSMDroid) |
| `ACCESS_FINE_LOCATION` + `ACCESS_COARSE_LOCATION` | **Sim** | O GPS. Pedidas juntas, como no Guia (Android 12+ deixa o usuário escolher "aproximada") |
| `FOREGROUND_SERVICE` | Não | Qualquer Foreground Service (slide) |
| `FOREGROUND_SERVICE_LOCATION` | Não | O tipo `location` (no projeto do professor era `FOREGROUND_SERVICE_SPECIAL_USE`) |
| `POST_NOTIFICATIONS` | **Sim**, só no Android 13+ | Mostrar a notificação na barra (o `ProjetoServicos` pede no `onCreate`) |

**Sobre `ACCESS_BACKGROUND_LOCATION`:** não é usada. Um Foreground Service do tipo `location` iniciado **enquanto o app está na tela** pode continuar usando a localização depois que o app é fechado. Como o Service é sempre iniciado pelo botão "Iniciar", isso é sempre verdade. A permissão de segundo plano só seria necessária para ler a localização sem nenhum Foreground Service.

**Se o usuário negar a notificação:** o Service roda do mesmo jeito, mas a notificação não aparece na barra. Vale avisar com um Toast e deixar seguir; só a localização é obrigatória.

### `AndroidManifest.xml`

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

<application ...>
    <activity android:name=".view.MainActivity" android:exported="true"> ... </activity>

    <service
        android:name=".servico.RastreamentoService"
        android:foregroundServiceType="location"
        android:exported="false" />
</application>
```

`exported="false"` (no projeto do professor está `true`): só o próprio app pode iniciar o Service. Nenhum outro app precisa dele.

### Dependências (`app/build.gradle.kts`)

```kotlin
// Mapa: as mesmas do MeuMapa / Guia Turístico
implementation(files("libs/osmbonuspack_6.9.0.aar"))
implementation("org.osmdroid:osmdroid-android:6.1.13")
implementation("org.apache.commons:commons-lang3:3.8.1")
implementation("com.google.code.gson:gson:2.8.6")
implementation("com.squareup.okhttp3:okhttp:4.7.2")

// MVVM
implementation("androidx.lifecycle:lifecycle-viewmodel:2.9.0")
implementation("androidx.lifecycle:lifecycle-livedata:2.9.0")

// Navegação
implementation("androidx.navigation:navigation-fragment:2.9.0")
implementation("androidx.navigation:navigation-ui:2.9.0")

// Localização
implementation("com.google.android.gms:play-services-location:21.4.0")
```

O `ServiceCompat` e o `NotificationCompat` vêm do `androidx.core`, que já entra pelo `appcompat`. Não precisa das bibliotecas de câmera.

## Fluxos

Quatro fluxos cobrem o enunciado inteiro. O terceiro é o que prova o "mesmo com o app fechado".

### 1. Iniciar o rastreamento

1. Na aba Rastrear, o usuário toca em **Iniciar**.
2. `RastreamentoFragment.aoClicarEmIniciar()` confere as permissões. Se faltar alguma, pede e espera o `onRequestPermissionsResult`.
3. `iniciarServico()` → `ContextCompat.startForegroundService(context, intent)`.
4. O Android cria o Service: `onCreate()` e depois `onStartCommand()`.
5. `onStartCommand` cria o canal, chama `ServiceCompat.startForeground(...)` (a notificação aparece), chama `repositorio.iniciarNovoTrajeto()` (lista vazia, `rastreando = true`) e liga o GPS.
6. O LiveData `rastreando` muda, e o cartão da tela fica verde, "Rastreando".

### 2. Gravando cada ponto

1. A cada \~3 s (ou 5 m andados), o GPS chama o `ouvinte` do Service.
2. `repositorio.adicionarPonto(lat, lng)` → adiciona na lista → `publicarESalvar()`.
3. O `setValue` avisa quem estiver observando: a aba Rastrear atualiza a quantidade e a distância; se o mapa estiver aberto, a linha cresce.
4. O `executor` grava o `trajeto.json`.

### 3. App fechado

1. O usuário sai do app ou o tira da tela de recentes. A Activity e os Fragments são destruídos e param de observar.
2. O Service **continua**: ele é um Foreground Service, a notificação continua na barra e o processo do app continua vivo.
3. O GPS continua chamando o `ouvinte`, e o repositório continua adicionando pontos e gravando o JSON. Nenhuma tela está ouvindo, e não precisa.
4. Quando o usuário reabre o app (pelo ícone ou tocando na notificação), os ViewModels pegam o **mesmo** repositório, que já tem todos os pontos. A tela mostra o trajeto completo, inclusive o que foi gravado com o app fechado.

### 4. Ver o caminho e parar

1. Aba **Mapa** → `MapaFragment` observa `getPontos()` → `desenharTrajeto()` desenha a Polyline, o marcador de início e o de posição atual. Na primeira vez, enquadra o caminho.
2. De volta à aba Rastrear, **Parar** → `pararServico()` → `stopService(intent)`.
3. O Android chama `onDestroy()` do Service: desliga o GPS e marca `rastreando = false`. A notificação some.
4. O trajeto fica salvo no JSON e continua aparecendo no mapa, inclusive depois de fechar e reabrir o app, até o próximo "Iniciar" ou "Limpar".

## Plano de implementação em etapas

Sete etapas, cada uma terminando num teste que precisa passar antes de seguir. A parte mais arriscada (o Service com localização) vem cedo, ainda sem mapa, para os erros aparecerem quando há pouco código.

- [ ] **1. Projeto base.** Novo projeto Empty Views Activity, pacote `br.edu.ifto.rastreador`. Copiar do Guia o `settings.gradle.kts`, o `.aar` e as dependências. Criar os 5 pacotes.
  - Checkpoint: o projeto sincroniza e abre uma tela vazia.
- [ ] **2. Model + repositório.** `PontoTrajeto` e `TrajetoRepositorio` (lista, LiveData, JSON).
  - Checkpoint: um botão temporário chama `adicionarPonto(-10.18, -48.33)`; fechar e reabrir o app e conferir no Device Explorer que o `trajeto.json` tem os pontos.
- [ ] **3. Service sem GPS (igual ao do professor).** `RastreamentoService` com `criarCanal()`, `criarNotificacao()` e `ServiceCompat.startForeground(..., FOREGROUND_SERVICE_TYPE_LOCATION)`. Manifest com o `<service>` e as permissões. Botões Iniciar e Parar chamando `startForegroundService` e `stopService`.
  - Checkpoint: Iniciar mostra a notificação; Parar faz ela sumir; o Logcat mostra `onCreate` e `onDestroy`.
- [ ] **4. Permissões + GPS no Service.** Pedir localização e notificação no Fragment antes de iniciar. No Service, `iniciarGps()` e o `ouvinte` chamando `adicionarPonto`.
  - Checkpoint: com o emulador simulando uma rota, o `Log.i` mostra os pontos chegando; o JSON cresce.
- [ ] **5. Tela Rastrear com MVVM.** `RastreamentoViewModel` (rastreando, pontos, distância) e o `RastreamentoFragment` observando.
  - Checkpoint: o cartão troca entre Rastreando e Parado; a quantidade e a distância sobem sozinhas.
- [ ] **6. Navegação + tela Mapa.** `MainActivity` com BottomNavigation e grafo. `MapaViewModel` e `MapaFragment` com a Polyline e os dois marcadores.
  - Checkpoint: a linha aparece e cresce enquanto a rota simulada roda.
- [ ] **7. Teste do "app fechado" e acabamento.** Fluxo 3 completo, botão Limpar, tocar na notificação abre o app, textos e cores.
  - Checkpoint: iniciar, tirar o app dos recentes, esperar 1 minuto, reabrir e ver no mapa o trecho gravado com o app fechado.

## Como testar no emulador e riscos

O emulador parado não gera trajeto: é preciso fazer o GPS dele "andar". Fora isso, os riscos são quase todos regras do Android para Foreground Service, e o plano já cobre cada uma.

### Fazendo o emulador andar

1. No emulador, abra os **três pontinhos** (Extended controls) → **Location**.
2. Na aba **Routes**, marque um ponto de partida e um de chegada no mapa e salve a rota. Outra opção: carregar um arquivo GPX ou KML na aba de pontos.
3. No app, toque em **Iniciar**. No emulador, toque em **Play route**. Dá para aumentar a velocidade (1x, 2x, 5x) para não esperar tanto.
4. Para o teste do app fechado: com a rota rodando, tire o app dos recentes, espere, reabra e confira o mapa.

Sem a rota, o emulador fica parado num ponto só, e o `setMinUpdateDistanceMeters(5)` faz com que quase nada seja gravado. Isso é esperado.

### Riscos e como o plano lida com eles

| Risco | O que acontece | Como evitar |
| --- | --- | --- |
| `startForeground` chamado tarde | O app fecha com erro alguns segundos depois de iniciar | Chamar logo no começo do `onStartCommand` (seção do Service) |
| Faltar `FOREGROUND_SERVICE_LOCATION` no Manifest | No Android 14+, o `startForeground` lança `SecurityException` | Manifest da seção de Permissões |
| Iniciar sem permissão de localização | Também `SecurityException` no `startForeground` com tipo `location` | O Fragment só inicia com permissão, e o Service confere de novo e faz `stopSelf()` |
| Notificação negada (Android 13+) | O Service roda, mas a notificação não aparece na barra | Pedir junto e avisar com um Toast; não bloquear |
| Celulares que economizam bateria (Xiaomi, alguns Samsung) | Podem matar o app mesmo com Foreground Service | Fora do controle do app; no emulador não acontece. Se o professor perguntar, citar como limitação |
| Mapa sem internet | O mapa aparece cinza, mas a linha e os marcadores são desenhados | OSMDroid precisa de rede para os pedaços do mapa |
| Muitos pontos no JSON | O arquivo é reescrito a cada ponto | A cada 3 s, 1 hora dá \~1.200 pontos, um arquivo pequeno. Não é problema para o trabalho |

### Perguntas prováveis do professor

- **Por que Foreground e não Background Service?** A partir do Android 8 (API 26), o sistema para os serviços em segundo plano alguns minutos depois que o app sai da tela (slide "Limitação de Background Service"). O Foreground continua porque o usuário está vendo a notificação.
- **Por que não Bound?** O Bound Service morre quando todos os clientes se desligam, e com o app fechado não há cliente.
- **Como a tela sabe dos pontos novos?** Pelo LiveData do repositório, que o Service alimenta.
- **O que o `START_NOT_STICKY` faz?** Se o sistema matar o Service, ele não é recriado sozinho.
