# Material de Estudo — Rastreador de Trajeto

## Visão Geral do Projeto

O app "Rastreador de Trajeto" captura a localização GPS do usuário em tempo real,
desenha o caminho percorrido no mapa e continua gravando mesmo com o app fechado
(em segundo plano), graças ao Foreground Service.

**Arquitetura:** MVVM (Model - View - ViewModel)
**Linguagem:** Java
**Mapa:** OSMDroid (OpenStreetMap)
**GPS:** FusedLocationProviderClient (Google Play Services)

---

## Estrutura de Pacotes

```
br.edu.ifto.rastreador
├── model/
│   └── PontoTrajeto.java          → Modelo de dados (latitude, longitude, horário)
├── repositorio/
│   └── TrajetoRepositorio.java    → Singleton que gerencia os pontos e salva em JSON
├── servico/
│   └── RastreamentoService.java   → Foreground Service que captura GPS em segundo plano
├── view/
│   ├── MainActivity.java          → Activity principal com navegação inferior
│   ├── RastreamentoFragment.java  → Tela de controle (iniciar/parar rastreamento)
│   └── MapaFragment.java          → Tela do mapa com o trajeto desenhado
└── viewmodel/
    ├── RastreamentoViewModel.java → ViewModel da tela de rastreamento
    └── MapaViewModel.java         → ViewModel da tela do mapa
```

---

## 1. FOREGROUND SERVICE (o coração do app)

### O que é um Service?

Um Service é um componente Android que roda em segundo plano, sem interface gráfica.
Diferente de uma Activity, ele não tem tela. Serve para tarefas que precisam continuar
rodando mesmo quando o usuário não está olhando para o app.

### O que é um FOREGROUND Service?

A partir do Android 8 (Oreo), o sistema mata Services em segundo plano para economizar
bateria. A solução é o Foreground Service: ele mostra uma notificação persistente ao
usuário, sinalizando que o app está fazendo algo importante. Em troca, o Android não
mata o Service.

**Regra:** Todo Foreground Service PRECISA de uma notificação visível.

### Permissões necessárias (AndroidManifest.xml)

```xml
<!-- Permissão para criar um Foreground Service -->
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />

<!-- Tipo específico: o Service usa localização -->
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />

<!-- GPS -->
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />

<!-- Notificação obrigatória no Android 13+ -->
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

E a declaração do Service dentro de `<application>`:

```xml
<service
    android:name=".servico.RastreamentoService"
    android:foregroundServiceType="location"
    android:exported="false" />
```

- `foregroundServiceType="location"` → diz ao Android que esse Service usa GPS
- `exported="false"` → só o nosso app pode iniciar esse Service

### RastreamentoService.java — linha por linha

```java
public class RastreamentoService extends Service {
```
Estende `Service`, a classe base para todos os services Android.

#### Campos principais

```java
private static final int NOTIFICATION_ID = 10;
private static final String CANAL_ID = "canalrastreamento";
```
- `NOTIFICATION_ID` → identificador único da notificação (qualquer número)
- `CANAL_ID` → identificador do canal de notificação (obrigatório no Android 8+)

```java
private TrajetoRepositorio repositorio;
private FusedLocationProviderClient fusedLocationClient;
```
- `repositorio` → onde os pontos GPS são armazenados
- `fusedLocationClient` → cliente do Google Play Services para receber localização

```java
private final LocationListener ouvinte = location ->
        repositorio.adicionarPonto(location.getLatitude(), location.getLongitude());
```
Esse é o callback que é chamado toda vez que o GPS captura uma nova posição.
Ele simplesmente pega a latitude e longitude e manda para o repositório salvar.

#### Ciclo de vida do Service

**onCreate()** → chamado UMA vez quando o Service é criado pela primeira vez:
```java
public void onCreate() {
    super.onCreate();
    repositorio = TrajetoRepositorio.getInstancia(this);
    fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
}
```
Inicializa o repositório e o cliente de localização.

**onStartCommand()** → chamado toda vez que alguém inicia o Service:
```java
public int onStartCommand(Intent intent, int flags, int startId) {
```

Passo 1 — Verificar permissão:
```java
if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        != PackageManager.PERMISSION_GRANTED) {
    stopSelf();
    return START_NOT_STICKY;
}
```
Se o usuário não deu permissão de localização, o Service se mata imediatamente.

Passo 2 — Criar canal de notificação e promover a Foreground:
```java
criarCanal();
ServiceCompat.startForeground(this, NOTIFICATION_ID, criarNotificacao(),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
```
`ServiceCompat.startForeground()` é o método que transforma o Service em Foreground.
Ele recebe:
- O ID da notificação
- O objeto Notification (a notificação que vai aparecer)
- O tipo do Foreground Service (LOCATION no nosso caso)

**IMPORTANTE:** Esse método DEVE ser chamado em até 5 segundos após o Service iniciar,
senão o Android lança uma exceção e mata o app.

Passo 3 — Iniciar o rastreamento GPS:
```java
repositorio.iniciarNovoTrajeto();
iniciarGps();
```

Passo 4 — Retornar o tipo de restart:
```java
return START_NOT_STICKY;
```
`START_NOT_STICKY` significa: se o Android matar o Service por falta de memória,
NÃO reinicie automaticamente. Outros valores possíveis:
- `START_STICKY` → reinicia o Service mas sem o Intent original
- `START_REDELIVER_INTENT` → reinicia e reenvia o último Intent

**onTaskRemoved()** → chamado quando o usuário remove o app das atividades recentes:
```java
public void onTaskRemoved(Intent rootIntent) {
    super.onTaskRemoved(rootIntent);
    repositorio.limparTrajeto();
    stopSelf();
}
```
Limpa os dados e para o Service. Sem esse método, o Service continuaria rodando
mesmo depois do usuário fechar o app pelo gerenciador de tarefas.

**onDestroy()** → chamado quando o Service é destruído (por stopSelf ou stopService):
```java
public void onDestroy() {
    super.onDestroy();
    fusedLocationClient.removeLocationUpdates(ouvinte);
    repositorio.definirRastreando(false);
}
```
Para de receber atualizações do GPS e marca como "não rastreando".

**onBind()** → obrigatório implementar, mas retorna null porque não usamos Bound Service:
```java
public IBinder onBind(Intent intent) {
    return null;
}
```
Existem dois tipos de Service:
- **Started Service** (o nosso) → roda independente, inicia com startService()
- **Bound Service** → se conecta a uma Activity, inicia com bindService()

#### Configuração do GPS

```java
private void iniciarGps() {
    LocationRequest request = new LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY, 3000)
            .setMinUpdateDistanceMeters(5)
            .build();

    fusedLocationClient.requestLocationUpdates(request, ouvinte, Looper.getMainLooper());
}
```

- `PRIORITY_HIGH_ACCURACY` → usa GPS + Wi-Fi + rede celular para máxima precisão
- `3000` → intervalo desejado de 3 segundos entre atualizações
- `setMinUpdateDistanceMeters(5)` → só envia nova posição se andou pelo menos 5 metros
- `Looper.getMainLooper()` → recebe os callbacks na thread principal

#### Notificação

No Android 8+, toda notificação precisa de um **canal** (NotificationChannel):
```java
private void criarCanal() {
    NotificationChannel canal = new NotificationChannel(
            CANAL_ID,                              // ID único do canal
            "Rastreamento",                        // Nome visível nas configurações
            NotificationManager.IMPORTANCE_DEFAULT // Nível de importância
    );
    canal.setDescription("Notificação do rastreamento de trajeto");

    NotificationManager gerenciador = getSystemService(NotificationManager.class);
    gerenciador.createNotificationChannel(canal);
}
```

Níveis de importância:
- `IMPORTANCE_HIGH` → faz barulho e aparece como heads-up
- `IMPORTANCE_DEFAULT` → faz barulho, aparece na barra
- `IMPORTANCE_LOW` → sem som, aparece na barra
- `IMPORTANCE_MIN` → sem som, só na gaveta de notificações

A notificação em si:
```java
private Notification criarNotificacao() {
    Intent abrirApp = new Intent(this, MainActivity.class);
    abrirApp.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
    PendingIntent pendingIntent = PendingIntent.getActivity(
            this, 0, abrirApp, PendingIntent.FLAG_IMMUTABLE);

    return new NotificationCompat.Builder(this, CANAL_ID)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle("Rastreando trajeto")
            .setContentText("Seu caminho está sendo gravado")
            .setOngoing(true)        // não pode ser deslizada para remover
            .setContentIntent(pendingIntent)  // ao tocar, abre o app
            .build();
}
```

- `PendingIntent` → uma "intenção futura": quando o usuário tocar na notificação,
  ela abre a MainActivity
- `FLAG_IMMUTABLE` → obrigatório no Android 12+, indica que o PendingIntent não
  pode ser modificado depois de criado
- `setOngoing(true)` → a notificação fica fixa, o usuário não consegue deslizar
  para removê-la (só some quando o Service para)

### Fluxo completo do Foreground Service

```
Usuário toca "Iniciar rastreamento"
    ↓
RastreamentoFragment chama ContextCompat.startForegroundService()
    ↓
Android cria o RastreamentoService → onCreate()
    ↓
Android chama onStartCommand()
    ↓
Service cria canal de notificação
    ↓
Service chama startForeground() → notificação aparece
    ↓
Service inicia GPS → começa a receber posições
    ↓
Cada posição recebida → repositorio.adicionarPonto()
    ↓
(O app pode ser fechado, o Service continua rodando)
    ↓
Usuário toca "Parar rastreamento" ou remove das recentes
    ↓
stopService() ou onTaskRemoved() → stopSelf()
    ↓
onDestroy() → remove GPS, notificação some
```

---

## 2. VIEWS (as telas do app)

### MainActivity.java — A Activity principal

A MainActivity é o "contêiner" que abriga todos os Fragments. Ela contém:
- **MaterialToolbar** → barra superior com o título
- **NavHostFragment** → área onde os Fragments aparecem
- **BottomNavigationView** → barra inferior com as abas "Rastrear" e "Mapa"

#### Navigation Component

O app usa o Navigation Component do Jetpack para navegar entre telas:

```java
NavHostFragment navHostFragment = (NavHostFragment)
        getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment);
navController = navHostFragment.getNavController();
```

O `NavController` controla qual Fragment está visível. O grafo de navegação é definido
no arquivo `res/navigation/grafico_navegacao.xml`, que lista os dois Fragments:
- `rastreamentoFragment` (tela inicial)
- `mapaFragment`

#### Navegação personalizada

```java
bottomNav.setOnItemSelectedListener(item -> {
    int destino = item.getItemId();
    if (navController.getCurrentDestination() != null
            && navController.getCurrentDestination().getId() == destino) {
        return true;  // já está na tela, não faz nada
    }
    NavOptions opcoes = new NavOptions.Builder()
            .setLaunchSingleTop(true)       // não cria duplicata do Fragment
            .setPopUpTo(R.id.rastreamentoFragment, false)  // limpa a pilha até o início
            .build();
    navController.navigate(destino, null, opcoes);
    return true;
});
```

- `setLaunchSingleTop(true)` → se o Fragment já existe no topo da pilha, reutiliza
  em vez de criar outro
- `setPopUpTo(...)` → remove Fragments intermediários da pilha de navegação

Isso evita o problema de acumular vários MapaFragments na memória, o que causaria
vazamento de memória pelo MapView.

### RastreamentoFragment.java — Tela de controle

Essa é a tela principal onde o usuário inicia e para o rastreamento.

#### Vinculação de Views

```java
public void onViewCreated(View view, Bundle savedInstanceState) {
    cardStatus = view.findViewById(R.id.card_status);
    txtStatus = view.findViewById(R.id.txt_status);
    txtPontos = view.findViewById(R.id.txt_pontos);
    btnIniciar = view.findViewById(R.id.btn_iniciar);
    btnParar = view.findViewById(R.id.btn_parar);
    // ...
```
O `findViewById` conecta as variáveis Java aos elementos visuais do layout XML.

#### ViewModel e LiveData (padrão Observer)

```java
viewModel = new ViewModelProvider(this).get(RastreamentoViewModel.class);

viewModel.getRastreando().observe(getViewLifecycleOwner(), this::atualizarStatus);
viewModel.getPontos().observe(getViewLifecycleOwner(), this::atualizarPontos);
viewModel.getDistanciaTotal().observe(getViewLifecycleOwner(), this::atualizarDistancia);
```

Isso é o padrão **Observer**: a View "observa" os dados do ViewModel. Quando os dados
mudam (ex: novo ponto GPS chega), o método correspondente é chamado automaticamente.

- `getRastreando()` retorna `LiveData<Boolean>` → true/false se está rastreando
- `getPontos()` retorna `LiveData<List<PontoTrajeto>>` → lista de pontos GPS
- `getDistanciaTotal()` retorna `LiveData<Float>` → distância em metros

`getViewLifecycleOwner()` garante que o observer é removido automaticamente quando
o Fragment é destruído, evitando vazamento de memória.

#### Iniciar o Service a partir da View

```java
btnIniciar.setOnClickListener(v -> {
    if (temPermissoes()) {
        iniciarServico();
    } else {
        pedirPermissoes();
    }
});
```

```java
private void iniciarServico() {
    Intent intent = new Intent(requireContext(), RastreamentoService.class);
    ContextCompat.startForegroundService(requireContext(), intent);
}
```

- `ContextCompat.startForegroundService()` → inicia o Service e avisa o Android
  que ele vai se promover a Foreground (obrigatório no Android 8+)
- Usar `startService()` normal em vez disso causaria crash no Android 8+

#### Parar o Service

```java
btnParar.setOnClickListener(v -> {
    pararServico();
    viewModel.limparTrajeto();
});

private void pararServico() {
    requireContext().stopService(new Intent(requireContext(), RastreamentoService.class));
}
```

`stopService()` chama o `onDestroy()` do Service, que remove o GPS e a notificação.

#### Permissões em tempo de execução (Runtime Permissions)

No Android 6+, permissões "perigosas" (como GPS) precisam ser pedidas em tempo de
execução, não basta declarar no Manifest:

```java
private boolean temPermissoes() {
    boolean localizacao = ContextCompat.checkSelfPermission(requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    boolean notificacao = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
            || ContextCompat.checkSelfPermission(requireContext(),
            Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    return localizacao && notificacao;
}
```

- `checkSelfPermission()` → verifica se a permissão já foi concedida
- No Android 13+ (TIRAMISU), a permissão de notificação também é obrigatória

```java
private void pedirPermissoes() {
    requestPermissions(new String[]{
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS
    }, COD_PERMISSOES);
}
```

Isso abre o diálogo do sistema pedindo permissão ao usuário. O resultado chega em:

```java
public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                       int[] grantResults) {
    // verifica se ACCESS_FINE_LOCATION foi concedida
    // se sim, inicia o Service
    // se não, mostra um Toast avisando
}
```

#### Atualização da UI

```java
private void atualizarStatus(Boolean rastreando) {
    boolean ativo = Boolean.TRUE.equals(rastreando);

    txtStatus.setText(ativo ? "Rastreando" : "Parado");
    cardStatus.setCardBackgroundColor(ContextCompat.getColor(requireContext(),
            ativo ? R.color.status_rastreando : R.color.status_parado));

    btnIniciar.setEnabled(!ativo);  // desabilita "Iniciar" quando rastreando
    btnParar.setEnabled(ativo);     // habilita "Parar" quando rastreando
}
```

Essa função é chamada automaticamente pelo LiveData toda vez que o estado muda.

### MapaFragment.java — Tela do mapa

#### Configuração do OSMDroid

```java
public View onCreateView(...) {
    Configuration.getInstance().setUserAgentValue(requireContext().getPackageName());
    File pastaMapa = new File(requireContext().getCacheDir(), "osmdroid");
    Configuration.getInstance().setOsmdroidBasePath(pastaMapa);
    Configuration.getInstance().setOsmdroidTileCache(new File(pastaMapa, "tiles"));
    return inflater.inflate(R.layout.fragment_mapa, container, false);
}
```

O OSMDroid precisa:
- `setUserAgentValue()` → identificação do app para o servidor de tiles
- Pastas de cache para armazenar os pedaços do mapa baixados da internet

#### Configuração do MapView

```java
mapView.setMultiTouchControls(true);  // permite zoom com dois dedos
mapView.setMaxZoomLevel(19.0);         // limite máximo de zoom (evita tiles vazios)
mapView.getZoomController().setVisibility(NEVER);  // esconde botões +/- de zoom
```

#### Overlays (camadas sobre o mapa)

O mapa tem 3 overlays (camadas desenhadas por cima do mapa):

1. **Polyline (linha do trajeto)**:
```java
linha = new Polyline(mapView);
linha.getOutlinePaint().setStrokeWidth(12f);     // largura da linha
linha.getOutlinePaint().setStrokeCap(Paint.Cap.ROUND);  // pontas arredondadas
```

2. **Marker de início (pino verde)**:
```java
marcadorInicio = new Marker(mapView);
marcadorInicio.setIcon(getDrawable(R.drawable.ic_marcador_inicio));
```

3. **Marker de localização atual (bolinha azul)**:
```java
marcadorMinhaLocalizacao = new Marker(mapView);
marcadorMinhaLocalizacao.setIcon(getDrawable(R.drawable.ic_minha_localizacao));
marcadorMinhaLocalizacao.setVisible(false);  // invisível até receber a primeira posição
```

#### Localização em tempo real no mapa

```java
private void iniciarLocalizacao() {
    fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireContext());

    LocationRequest request = new LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY, 3000).build();

    locationCallback = new LocationCallback() {
        public void onLocationResult(LocationResult locationResult) {
            double lat = locationResult.getLastLocation().getLatitude();
            double lng = locationResult.getLastLocation().getLongitude();

            GeoPoint ponto = new GeoPoint(lat, lng);
            marcadorMinhaLocalizacao.setPosition(ponto);
            marcadorMinhaLocalizacao.setVisible(true);
            mapView.invalidate();  // redesenha o mapa

            if (primeiraLocalizacao) {
                primeiraLocalizacao = false;
                // se não tem trajeto, centraliza no usuário
                if (pontos == null || pontos.isEmpty()) {
                    mapView.getController().animateTo(ponto);
                }
            }
        }
    };

    fusedLocationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper());
}
```

Esse LocationCallback é independente do Service. Ele roda apenas quando o MapaFragment
está visível e serve para mostrar a bolinha azul da posição atual.

#### Desenhar o trajeto

```java
private void desenharTrajeto(List<PontoTrajeto> pontos) {
    // converte PontoTrajeto → GeoPoint (formato do OSMDroid)
    List<GeoPoint> geoPontos = new ArrayList<>();
    for (PontoTrajeto p : pontos) {
        geoPontos.add(new GeoPoint(p.getLatitude(), p.getLongitude()));
    }

    linha.setPoints(geoPontos);                    // atualiza a linha
    marcadorInicio.setPosition(geoPontos.get(0));  // posiciona o pino verde no início

    mapView.invalidate();  // redesenha
}
```

Essa função é chamada automaticamente pelo LiveData toda vez que um novo ponto chega.

#### Enquadrar o caminho na tela

```java
private void enquadrarCaminho() {
    BoundingBox caixa = BoundingBox.fromGeoPoints(geoPontos);
    mapView.zoomToBoundingBox(caixa, true, 64);
}
```

`BoundingBox` calcula o menor retângulo que contém todos os pontos, e
`zoomToBoundingBox` ajusta o zoom para que tudo caiba na tela (com 64px de margem).

#### Ciclo de vida do MapView

```java
public void onResume() { mapView.onResume(); }

public void onPause() {
    viewModel.salvarPosicaoDoMapa(...);  // salva posição/zoom atuais
    mapView.onPause();
}

public void onDestroyView() {
    fusedLocationClient.removeLocationUpdates(locationCallback);  // para o GPS do mapa
    mapView.onDetach();  // libera recursos do mapa
}
```

O MapView precisa que seus métodos de ciclo de vida sejam chamados corretamente,
senão pode causar vazamento de memória ou crash.

---

## 3. MVVM — Como as partes se conectam

```
┌──────────────┐    observa     ┌───────────────────┐    acessa    ┌──────────────────┐
│     VIEW     │ ◄──────────── │    VIEWMODEL       │ ◄────────── │   REPOSITORIO    │
│  (Fragment)  │   LiveData    │ (RastreamentoVM)   │             │ (TrajetoRepo)    │
│              │               │                    │             │                  │
│ - btnIniciar │               │ - getRastreando()  │             │ - lista de       │
│ - txtPontos  │               │ - getPontos()      │             │   PontoTrajeto   │
│ - txtStatus  │               │ - getDistancia()   │             │ - salva em JSON  │
└──────────────┘               └───────────────────┘             └──────────────────┘
       │                                                                   ▲
       │ startForegroundService()                                         │
       ▼                                                                   │
┌──────────────┐                                                          │
│   SERVICE    │ ─────── adicionarPonto() ────────────────────────────────┘
│ (Foreground) │
│              │
│ - GPS ativo  │
│ - notificação│
└──────────────┘
```

**Fluxo de dados:**
1. O Service recebe posição do GPS
2. Chama `repositorio.adicionarPonto()`
3. O repositório atualiza o `MutableLiveData<List<PontoTrajeto>>`
4. O ViewModel expõe esse LiveData como `LiveData` (somente leitura)
5. O Fragment, que está observando, recebe a atualização automaticamente
6. A UI é atualizada (novo ponto no mapa, contadores atualizados)

---

## 4. MODEL — PontoTrajeto.java

```java
public class PontoTrajeto {
    private final double latitude;   // ex: -10.19940
    private final double longitude;  // ex: -48.31250
    private final long dataHora;     // ex: 1732405598000 (timestamp em milissegundos)

    public float distanciaAte(PontoTrajeto outro) {
        float[] resultado = new float[1];
        Location.distanceBetween(latitude, longitude,
                outro.latitude, outro.longitude, resultado);
        return resultado[0];  // distância em metros
    }
}
```

`Location.distanceBetween()` é um método do Android que calcula a distância em metros
entre dois pontos geográficos usando a fórmula de Vincenty (mais precisa que Haversine).

---

## 5. REPOSITORIO — TrajetoRepositorio.java

### Padrão Singleton

```java
private static TrajetoRepositorio instancia;

public static synchronized TrajetoRepositorio getInstancia(Context context) {
    if (instancia == null)
        instancia = new TrajetoRepositorio(context.getApplicationContext());
    return instancia;
}
```

**Singleton** garante que existe apenas UMA instância do repositório em todo o app.
Isso é essencial porque tanto o Service quanto os ViewModels precisam acessar a
MESMA lista de pontos.

`synchronized` evita que duas threads criem duas instâncias ao mesmo tempo.

### Persistência em JSON

O repositório salva os pontos no arquivo `trajeto.json` usando `org.json`:

```java
private void publicarESalvar() {
    pontos.setValue(new ArrayList<>(lista));  // notifica os observers

    String json = paraJson(lista);
    executor.execute(() -> {                 // salva em background thread
        try (FileWriter escritor = new FileWriter(arquivo)) {
            escritor.write(json);
        }
    });
}
```

- `pontos.setValue()` → atualiza o LiveData na thread principal (notifica os Fragments)
- `executor.execute()` → salva o arquivo em uma thread separada para não travar a UI

O `ExecutorService` é uma forma simples de rodar tarefas em background sem criar
threads manualmente.

---

## 6. Resumo — Conceitos importantes para a prova

| Conceito | O que é | Onde aparece no projeto |
|---|---|---|
| Foreground Service | Service com notificação obrigatória que roda em 2° plano | RastreamentoService |
| startForeground() | Método que promove o Service a Foreground | onStartCommand() |
| NotificationChannel | Canal obrigatório no Android 8+ para notificações | criarCanal() |
| START_NOT_STICKY | Service não reinicia se o Android matar ele | onStartCommand() return |
| onTaskRemoved() | Chamado quando o app é removido das recentes | RastreamentoService |
| FusedLocationProvider | API do Google para GPS de alta precisão | Service e MapaFragment |
| LocationRequest | Configuração do GPS (intervalo, precisão, distância mínima) | iniciarGps() |
| LiveData | Dados observáveis que respeitam o ciclo de vida | TrajetoRepositorio |
| Observer pattern | View observa dados e reage quando mudam | Fragment.observe() |
| ViewModel | Sobrevive a rotação de tela, conecta View ao Model | RastreamentoViewModel |
| Singleton | Uma única instância compartilhada | TrajetoRepositorio |
| NavController | Controla navegação entre Fragments | MainActivity |
| OSMDroid | Biblioteca de mapas OpenStreetMap | MapaFragment |
| Polyline | Linha desenhada no mapa conectando pontos | MapaFragment |
| Marker | Ícone posicionado no mapa (início, localização atual) | MapaFragment |
| Runtime Permissions | Permissões pedidas ao usuário em tempo de execução | RastreamentoFragment |
| ExecutorService | Thread pool para executar tarefas em background | TrajetoRepositorio |
