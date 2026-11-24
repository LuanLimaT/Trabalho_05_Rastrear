package br.edu.ifto.rastreador.view;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.card.MaterialCardView;

import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

import br.edu.ifto.rastreador.R;
import br.edu.ifto.rastreador.model.PontoTrajeto;
import br.edu.ifto.rastreador.servico.RastreamentoService;
import br.edu.ifto.rastreador.viewmodel.RastreamentoViewModel;

public class RastreamentoFragment extends Fragment {

    private static final int COD_PERMISSOES = 100;

    private RastreamentoViewModel viewModel;

    private MaterialCardView cardStatus;
    private TextView txtStatus, txtPontos, txtDistancia, txtInicio, txtAviso;
    private Button btnIniciar, btnParar;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_rastreamento, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        cardStatus = view.findViewById(R.id.card_status);
        txtStatus = view.findViewById(R.id.txt_status);
        txtPontos = view.findViewById(R.id.txt_pontos);
        txtDistancia = view.findViewById(R.id.txt_distancia);
        txtInicio = view.findViewById(R.id.txt_inicio);
        txtAviso = view.findViewById(R.id.txt_aviso);
        btnIniciar = view.findViewById(R.id.btn_iniciar);
        btnParar = view.findViewById(R.id.btn_parar);

        viewModel = new ViewModelProvider(this).get(RastreamentoViewModel.class);

        viewModel.getRastreando().observe(getViewLifecycleOwner(), this::atualizarStatus);

        viewModel.getPontos().observe(getViewLifecycleOwner(), this::atualizarPontos);

        viewModel.getDistanciaTotal().observe(getViewLifecycleOwner(), this::atualizarDistancia);

        btnIniciar.setOnClickListener(v -> {
            if (temPermissoes()) {
                iniciarServico();
            } else {
                pedirPermissoes();
            }
        });

        btnParar.setOnClickListener(v -> {
            pararServico();
            viewModel.limparTrajeto();
        });
    }

    private void iniciarServico() {
        Intent intent = new Intent(requireContext(), RastreamentoService.class);
        ContextCompat.startForegroundService(requireContext(), intent);
    }

    private void pararServico() {
        requireContext().stopService(new Intent(requireContext(), RastreamentoService.class));
    }

    private boolean temPermissoes() {
        boolean localizacao = ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean notificacao = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        return localizacao && notificacao;
    }

    private void pedirPermissoes() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.POST_NOTIFICATIONS
            }, COD_PERMISSOES);
        } else {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, COD_PERMISSOES);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != COD_PERMISSOES) return;

        boolean localizacaoConcedida = false;
        for (int i = 0; i < permissions.length; i++) {
            if (permissions[i].equals(Manifest.permission.ACCESS_FINE_LOCATION)
                    && grantResults[i] == PackageManager.PERMISSION_GRANTED) {
                localizacaoConcedida = true;
                break;
            }
        }

        if (localizacaoConcedida) {
            iniciarServico();
        } else {
            Toast.makeText(requireContext(),
                    "A permissão de localização é necessária para rastrear",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void atualizarStatus(Boolean rastreando) {
        boolean ativo = Boolean.TRUE.equals(rastreando);

        txtStatus.setText(ativo ? "Rastreando" : "Parado");
        cardStatus.setCardBackgroundColor(ContextCompat.getColor(requireContext(),
                ativo ? R.color.status_rastreando : R.color.status_parado));
        txtStatus.setTextColor(ContextCompat.getColor(requireContext(),
                ativo ? R.color.status_rastreando_texto : R.color.texto_status));

        btnIniciar.setEnabled(!ativo);
        btnParar.setEnabled(ativo);

        txtAviso.setVisibility(ativo ? View.VISIBLE : View.GONE);
    }

    private void atualizarPontos(List<PontoTrajeto> pontos) {
        int qtd = pontos != null ? pontos.size() : 0;
        txtPontos.setText(String.valueOf(qtd));

        if (pontos != null && !pontos.isEmpty()) {
            long primeiroHora = pontos.get(0).getDataHora();
            String horaFormatada = new SimpleDateFormat("HH:mm", Locale.getDefault())
                    .format(primeiroHora);
            txtInicio.setText(horaFormatada);
        } else {
            txtInicio.setText("--:--");
        }

    }

    private void atualizarDistancia(Float distancia) {
        if (distancia == null || distancia == 0f) {
            txtDistancia.setText("0 m");
            return;
        }
        if (distancia < 1000) {
            txtDistancia.setText(String.format(Locale.getDefault(), "%.0f m", distancia));
        } else {
            txtDistancia.setText(String.format(Locale.getDefault(), "%.1f km", distancia / 1000));
        }
    }
}
