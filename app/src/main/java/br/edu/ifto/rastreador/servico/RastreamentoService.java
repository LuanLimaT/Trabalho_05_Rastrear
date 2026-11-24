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

public class RastreamentoService extends Service {

    private static final String TAG = "RastreamentoService";
    private static final int NOTIFICATION_ID = 10;
    private static final String CANAL_ID = "canalrastreamento";

    private TrajetoRepositorio repositorio;
    private FusedLocationProviderClient fusedLocationClient;

    private final LocationListener ouvinte = location ->
            repositorio.adicionarPonto(location.getLatitude(), location.getLongitude());

    @Override
    public void onCreate() {
        super.onCreate();
        Log.i(TAG, "onCreate: Service criado");
        repositorio = TrajetoRepositorio.getInstancia(this);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.i(TAG, "onStartCommand: promovendo a primeiro plano");

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Sem permissão de localização, parando o Service");
            stopSelf();
            return START_NOT_STICKY;
        }

        criarCanal();
        ServiceCompat.startForeground(this, NOTIFICATION_ID, criarNotificacao(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);

        repositorio.iniciarNovoTrajeto();
        iniciarGps();

        return START_NOT_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        Log.i(TAG, "onTaskRemoved: app removido das recentes, parando Service");
        repositorio.limparTrajeto();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.i(TAG, "onDestroy: Service destruído");
        fusedLocationClient.removeLocationUpdates(ouvinte);
        repositorio.definirRastreando(false);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @SuppressLint("MissingPermission")
    private void iniciarGps() {
        LocationRequest request = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, 3000)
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
        gerenciador.createNotificationChannel(canal);
    }

    private Notification criarNotificacao() {
        Intent abrirApp = new Intent(this, MainActivity.class);
        abrirApp.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, abrirApp, PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CANAL_ID)
                .setSmallIcon(R.drawable.ic_notificacao)
                .setContentTitle("Rastreando trajeto")
                .setContentText("Seu caminho está sendo gravado")
                .setOngoing(true)
                .setContentIntent(pendingIntent)
                .build();
    }
}
