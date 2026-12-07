package br.edu.ifto.rastreador.servico;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationListener;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

import br.edu.ifto.rastreador.R;
import br.edu.ifto.rastreador.repositorio.TrajetoRepositorio;
import br.edu.ifto.rastreador.view.MainActivity;

// Foreground Service: roda com notificacao visivel para o Android nao matar.
public class RastreamentoService extends Service {

    private static final String TAG = "RastreamentoService";
    private static final int NOTIFICATION_ID = 10;
    private static final String CANAL_ID = "canalrastreamento";

    private TrajetoRepositorio repositorio;
    private FusedLocationProviderClient fusedLocationClient;
    //obter a localização do dispositivo

    // Callback chamado a cada nova posicao do GPS.
    private final LocationListener ouvinte = location ->
            repositorio.adicionarPonto(location.getLatitude(), location.getLongitude());

    @Override
    public void onCreate() {
        super.onCreate();
        Log.i(TAG, "onCreate: Service criado");
        // Pega a instancia unica do repositorio
        // Assim, Service e Fragments compartilham a mesma lista de pontos.
        repositorio = TrajetoRepositorio.getInstancia(this);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.i(TAG, "onStartCommand: promovendo a primeiro plano");

        // Checagem : se a permissao foi revogada entre o clique e a chegada aqui
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Sem permissão de localização, parando o Service");
            stopSelf();
            return START_NOT_STICKY;
        }

        // Precisa criar o canal ANTES de chamar startForeground().
        criarCanal();
        // Promove a primeiro plano e mostra a notificacao.
        // Tem que acontecer nos primeiros ~5 segundos, senao o Android mata o app.
        ServiceCompat.startForeground(this, NOTIFICATION_ID, criarNotificacao(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);

        // Limpa pontos do trajeto anterior e marca rastreando = true.
        // Assim cada "Iniciar" comeca um caminho do zero.
        repositorio.iniciarNovoTrajeto();
        iniciarGps();

        // START_NOT_STICKY: se o sistema matar o Service por falta de memoria,
        // Não reinicia sozinho. O usuario precisa tocar "Iniciar" de novo.
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.i(TAG, "onDestroy: Service destruído");
        // Para de pedir posicoes ao GPS. Sem isso, o FusedLocation continuaria consumindo bateria mesmo depois do Service morrer
        fusedLocationClient.removeLocationUpdates(ouvinte);
        // Avisa a UI que nao estamos mais rastreando (muda botoes e status).
        repositorio.definirRastreando(false);
    }

    @Override
    public IBinder onBind(Intent intent) {
        // Retorna null porque usei Started Service, nao Bound Service.
        // Ninguem precisa se "ligar" a esse Service; ele roda independente.
        return null;
    }

    @SuppressLint("MissingPermission")
    private void iniciarGps() {
        LocationRequest request = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, 3000)  // A cada 3 segundos
                // So envia atualizacao se o usuario andou pelo menos 5 metros.
                .setMinUpdateDistanceMeters(5)
                .build();
        fusedLocationClient.requestLocationUpdates(request, ouvinte, Looper.getMainLooper());
        Log.i(TAG, "GPS ligado: alta precisão, 3s, 5m");
    }

    private void criarCanal() {
        NotificationChannel canal = new NotificationChannel(
                CANAL_ID,
                "Rastreamento",
                NotificationManager.IMPORTANCE_DEFAULT);
        canal.setDescription("Notificação do rastreamento de trajeto");

        NotificationManager gerenciador = getSystemService(NotificationManager.class);
        // createNotificationChannel pode ser chamado varias vezes sem problema, se o canal ja existe ele simplesmente ignora.
        gerenciador.createNotificationChannel(canal);
    }

    private Notification criarNotificacao() {
        // Ao tocar na notificacao, abre a MainActivity (volta pro app).
        Intent abrirApp = new Intent(this, MainActivity.class);
        // SINGLE_TOP evita criar uma segunda instancia da Activity se ela ja existe.
        abrirApp.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        // PendingIntent encapsula a intencao para o sistema executar no futuro.
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, abrirApp, PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CANAL_ID)
                .setSmallIcon(R.drawable.ic_notificacao)
                .setContentTitle("Rastreando trajeto")
                .setContentText("Seu caminho está sendo gravado")
                // setOngoing(true): a notificacao fica fixa, o usuario
                // nao consegue arrastar pra descartar. So some quando o Service para.
                .setOngoing(true)
                .setContentIntent(pendingIntent)
                .build();
    }
}
