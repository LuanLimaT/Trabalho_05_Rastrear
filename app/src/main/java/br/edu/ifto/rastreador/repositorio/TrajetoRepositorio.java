package br.edu.ifto.rastreador.repositorio;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import br.edu.ifto.rastreador.model.PontoTrajeto;

public class TrajetoRepositorio {

    private static final String TAG = "TrajetoRepositorio";
    private static final String NOME_ARQUIVO = "trajeto.json";

    private static TrajetoRepositorio instancia;

    private final File arquivo;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler threadPrincipal = new Handler(Looper.getMainLooper());

    private final List<PontoTrajeto> lista = new ArrayList<>();

    private final MutableLiveData<List<PontoTrajeto>> pontos = new MutableLiveData<>();

    private final MutableLiveData<Boolean> rastreando = new MutableLiveData<>(false);

    public static synchronized TrajetoRepositorio getInstancia(Context context) {
        if (instancia == null)
            instancia = new TrajetoRepositorio(context.getApplicationContext());
        return instancia;
    }

    private TrajetoRepositorio(Context context) {
        arquivo = new File(context.getFilesDir(), NOME_ARQUIVO);
        carregarDoArquivo();
    }

    public LiveData<List<PontoTrajeto>> getPontos() {
        return pontos;
    }

    public LiveData<Boolean> getRastreando() {
        return rastreando;
    }

    public void adicionarPonto(double latitude, double longitude) {
        PontoTrajeto ponto = new PontoTrajeto(latitude, longitude, System.currentTimeMillis());
        lista.add(ponto);
        Log.i(TAG, "Ponto adicionado: " + latitude + ", " + longitude
                + " (total: " + lista.size() + ")");
        publicarESalvar();
    }

    public void iniciarNovoTrajeto() {
        lista.clear();
        rastreando.setValue(true);
        publicarESalvar();
    }

    public void definirRastreando(boolean valor) {
        rastreando.setValue(valor);
    }

    public void limparTrajeto() {
        lista.clear();
        publicarESalvar();
    }

    private void carregarDoArquivo() {
        executor.execute(() -> {
            List<PontoTrajeto> lidos = lerArquivo();

            threadPrincipal.post(() -> {
                lista.addAll(0, lidos);
                pontos.setValue(new ArrayList<>(lista));
            });
        });
    }

    private void publicarESalvar() {
        pontos.setValue(new ArrayList<>(lista));

        String json = paraJson(lista);
        executor.execute(() -> {
            try (FileWriter escritor = new FileWriter(arquivo)) {
                escritor.write(json);
            } catch (Exception e) {
                Log.e(TAG, "Erro ao salvar o trajeto", e);
            }
        });
    }

    private List<PontoTrajeto> lerArquivo() {
        List<PontoTrajeto> lidos = new ArrayList<>();
        if (!arquivo.exists()) return lidos;

        try (BufferedReader buffer = new BufferedReader(new FileReader(arquivo))) {
            StringBuilder dadosJson = new StringBuilder();
            String linha;
            while ((linha = buffer.readLine()) != null)
                dadosJson.append(linha);

            JSONArray array = new JSONArray(dadosJson.toString());
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                lidos.add(new PontoTrajeto(
                        obj.getDouble("latitude"),
                        obj.getDouble("longitude"),
                        obj.getLong("dataHora")));
            }
        } catch (Exception e) {
            Log.e(TAG, "Erro ao ler o trajeto", e);
        }
        return lidos;
    }

    private String paraJson(List<PontoTrajeto> pontosParaSalvar) {
        JSONArray array = new JSONArray();
        try {
            for (PontoTrajeto ponto : pontosParaSalvar) {
                JSONObject obj = new JSONObject();
                obj.put("latitude", ponto.getLatitude());
                obj.put("longitude", ponto.getLongitude());
                obj.put("dataHora", ponto.getDataHora());
                array.put(obj);
            }
        } catch (Exception e) {
            Log.e(TAG, "Erro ao montar o JSON", e);
        }
        return array.toString();
    }
}
