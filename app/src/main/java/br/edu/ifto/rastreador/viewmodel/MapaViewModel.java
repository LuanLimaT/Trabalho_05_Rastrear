package br.edu.ifto.rastreador.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import java.util.List;

import br.edu.ifto.rastreador.model.PontoTrajeto;
import br.edu.ifto.rastreador.repositorio.TrajetoRepositorio;

// ViewModel do MapaFragment. Alem de expor os dados do repositorio,
// guarda a posicao/zoom do mapa para restaurar apos rotacao de tela.
// (O MapView perde o estado quando o Fragment e recriado.)
public class MapaViewModel extends AndroidViewModel {

    private final TrajetoRepositorio repositorio;

    // Estado do mapa preservado entre recriacoes do Fragment.
    private double centroLatitude = 0;
    private double centroLongitude = 0;
    private double zoom = 3;  // zoom inicial bem afastado

    // Evita enquadrar o caminho toda vez que o LiveData emite.
    // So enquadra na primeira vez; depois o usuario navega livremente.
    private boolean jaCentralizou = false;

    public MapaViewModel(@NonNull Application application) {
        super(application);
        repositorio = TrajetoRepositorio.getInstancia(application);
    }

    public LiveData<List<PontoTrajeto>> getPontos() {
        return repositorio.getPontos();
    }

    public LiveData<Boolean> getRastreando() {
        return repositorio.getRastreando();
    }

    // Chamado no onPause do Fragment: salva onde o usuario estava olhando.
    public void salvarPosicaoDoMapa(double latitude, double longitude, double zoom) {
        this.centroLatitude = latitude;
        this.centroLongitude = longitude;
        this.zoom = zoom;
    }

    public double getCentroLatitude() { return centroLatitude; }
    public double getCentroLongitude() { return centroLongitude; }
    public double getZoom() { return zoom; }

    public boolean isJaCentralizou() { return jaCentralizou; }
    public void setJaCentralizou(boolean valor) { jaCentralizou = valor; }
}
