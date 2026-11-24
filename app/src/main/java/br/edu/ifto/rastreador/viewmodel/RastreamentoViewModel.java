package br.edu.ifto.rastreador.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import java.util.List;

import br.edu.ifto.rastreador.model.PontoTrajeto;
import br.edu.ifto.rastreador.repositorio.TrajetoRepositorio;

public class RastreamentoViewModel extends AndroidViewModel {

    private final TrajetoRepositorio repositorio;

    private final MediatorLiveData<Float> distanciaTotal = new MediatorLiveData<>();

    public RastreamentoViewModel(@NonNull Application application) {
        super(application);
        repositorio = TrajetoRepositorio.getInstancia(application);

        distanciaTotal.addSource(repositorio.getPontos(), pontos -> {
            distanciaTotal.setValue(calcularDistancia(pontos));
        });
    }

    public LiveData<Boolean> getRastreando() {
        return repositorio.getRastreando();
    }

    public LiveData<List<PontoTrajeto>> getPontos() {
        return repositorio.getPontos();
    }

    public LiveData<Float> getDistanciaTotal() {
        return distanciaTotal;
    }

    public void limparTrajeto() {
        repositorio.limparTrajeto();
    }

    private float calcularDistancia(List<PontoTrajeto> pontos) {
        if (pontos == null || pontos.size() < 2) return 0f;

        float total = 0f;
        for (int i = 0; i < pontos.size() - 1; i++) {
            total += pontos.get(i).distanciaAte(pontos.get(i + 1));
        }
        return total;
    }
}
