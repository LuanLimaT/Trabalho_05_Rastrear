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

// Singleton que armazena os pontos do trajeto e persiste em JSON.
// E o "unico dono da verdade": Service e ViewModels acessam a mesma instancia.
public class TrajetoRepositorio {

    private static final String TAG = "TrajetoRepositorio";
    private static final String NOME_ARQUIVO = "trajeto.json";

    private static TrajetoRepositorio instancia;

    private final File arquivo;
    // Thread pool com 1 thread: garante que as escritas no arquivo acontecem em ordem,
    // sem bloquear a thread principal (que cuida da UI).
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    // Handler para postar acoes na thread principal a partir de threads de background.
    private final Handler threadPrincipal = new Handler(Looper.getMainLooper());

    // Lista interna mutavel — a "fonte da verdade" dos pontos.
    private final List<PontoTrajeto> lista = new ArrayList<>();

    // LiveData que os ViewModels observam. Toda vez que a lista muda,
    // os Fragments sao notificados automaticamente.
    private final MutableLiveData<List<PontoTrajeto>> pontos = new MutableLiveData<>();

    // Indica se o Service esta rodando. Usado para mudar status e botoes na UI.
    private final MutableLiveData<Boolean> rastreando = new MutableLiveData<>(false);

    // synchronized evita que duas threads criem duas instancias ao mesmo tempo.
    // getApplicationContext() garante que o Context nao vaza
    // (Activity pode ser destruida, Application vive enquanto o app existir).
    public static synchronized TrajetoRepositorio getInstancia(Context context) {
        if (instancia == null)
            instancia = new TrajetoRepositorio(context.getApplicationContext());
        return instancia;
    }

    private TrajetoRepositorio(Context context) {
        arquivo = new File(context.getFilesDir(), NOME_ARQUIVO);
        // Carrega pontos do arquivo ao iniciar, para que o trajeto obreviva ao fechamento do app.
        carregarDoArquivo();
    }

    // Retorna LiveData (somente leitura),os ViewModels podem observar mas nao alterar diretamente.
    public LiveData<List<PontoTrajeto>> getPontos() {
        return pontos;
    }

    public LiveData<Boolean> getRastreando() {
        return rastreando;
    }

    // Chamado pelo GPS do Service a cada nova posicao capturada.
    public void adicionarPonto(double latitude, double longitude) {
        PontoTrajeto ponto = new PontoTrajeto(latitude, longitude, System.currentTimeMillis());
        lista.add(ponto);
        Log.i(TAG, "Ponto adicionado: " + latitude + ", " + longitude
                + " (total: " + lista.size() + ")");
        publicarESalvar();
    }

    // Chamado no onStartCommand: limpa o trajeto anterior e marca como rastreando.
    // Cada "Iniciar" comeca do zero.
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

    // Le o arquivo JSON em background e posta o resultado na thread principal.
    // Feito no construtor para restaurar o trajeto salvo anteriormente.
    private void carregarDoArquivo() {
        executor.execute(() -> {
            List<PontoTrajeto> lidos = lerArquivo();

            // threadPrincipal.post() porque setValue() do LiveData
            // so pode ser chamado na main thread.
            threadPrincipal.post(() -> {
                lista.addAll(0, lidos);
                pontos.setValue(new ArrayList<>(lista));
            });
        });
    }

    // Publica os pontos no LiveData e salva em arquivo.
    // new ArrayList<>(lista) cria uma copia para o LiveData nao apontar
    // para a mesma referencia da lista interna (evita bugs de concorrencia).
    private void publicarESalvar() {
        pontos.setValue(new ArrayList<>(lista));

        // Converte para JSON na main thread (rapido) e grava no arquivo
        // em background (I/O lento).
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
