package br.edu.ifto.rastreador.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import java.util.List;

import br.edu.ifto.rastreador.model.PontoTrajeto;
import br.edu.ifto.rastreador.repositorio.TrajetoRepositorio;

public class MapaViewModel extends AndroidViewModel {

    private final TrajetoRepositorio repositorio;

    private double centroLatitude = 0;
    private double centroLongitude = 0;
    private double zoom = 3;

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
