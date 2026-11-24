package br.edu.ifto.rastreador.view;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import android.graphics.Color;
import android.graphics.Paint;

import org.osmdroid.api.IMapController;
import org.osmdroid.config.Configuration;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import br.edu.ifto.rastreador.R;
import br.edu.ifto.rastreador.model.PontoTrajeto;
import br.edu.ifto.rastreador.viewmodel.MapaViewModel;

public class MapaFragment extends Fragment {

    private MapaViewModel viewModel;
    private MapView mapView;
    private TextView txtResumo;

    private Polyline linha;
    private Marker marcadorInicio;
    private Marker marcadorMinhaLocalizacao;

    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private boolean primeiraLocalizacao = true;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        Configuration.getInstance().setUserAgentValue(requireContext().getPackageName());
        File pastaMapa = new File(requireContext().getCacheDir(), "osmdroid");
        Configuration.getInstance().setOsmdroidBasePath(pastaMapa);
        Configuration.getInstance().setOsmdroidTileCache(new File(pastaMapa, "tiles"));
        return inflater.inflate(R.layout.fragment_mapa, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(MapaViewModel.class);
        txtResumo = view.findViewById(R.id.txt_resumo);

        configurarMapa(view);

        FloatingActionButton fabEnquadrar = view.findViewById(R.id.fab_enquadrar);
        fabEnquadrar.setOnClickListener(v -> enquadrarCaminho());

        viewModel.getPontos().observe(getViewLifecycleOwner(), this::desenharTrajeto);

        viewModel.getRastreando().observe(getViewLifecycleOwner(), rastreando ->
                atualizarResumo(viewModel.getPontos().getValue(), rastreando));

        iniciarLocalizacao();
    }

    private void configurarMapa(View view) {
        mapView = view.findViewById(R.id.mapview);
        mapView.setMultiTouchControls(true);
        mapView.setMaxZoomLevel(19.0);
        mapView.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);

        mapView.setTilesScaledToDpi(true);
        mapView.getOverlayManager().getTilesOverlay()
                .setLoadingBackgroundColor(Color.TRANSPARENT);

        IMapController controller = mapView.getController();
        controller.setZoom(viewModel.getZoom());
        controller.setCenter(new GeoPoint(
                viewModel.getCentroLatitude(), viewModel.getCentroLongitude()));

        linha = new Polyline(mapView);
        linha.getOutlinePaint().setColor(
                ContextCompat.getColor(requireContext(), R.color.trajeto));
        linha.getOutlinePaint().setStrokeWidth(12f);
        linha.getOutlinePaint().setStrokeCap(Paint.Cap.ROUND);
        linha.getOutlinePaint().setStrokeJoin(Paint.Join.ROUND);
        linha.getOutlinePaint().setAntiAlias(true);
        linha.setInfoWindow(null);
        mapView.getOverlays().add(linha);

        marcadorInicio = new Marker(mapView);
        marcadorInicio.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        marcadorInicio.setIcon(ContextCompat.getDrawable(requireContext(), R.drawable.ic_marcador_inicio));
        marcadorInicio.setInfoWindow(null);
        mapView.getOverlays().add(marcadorInicio);

        marcadorMinhaLocalizacao = new Marker(mapView);
        marcadorMinhaLocalizacao.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
        marcadorMinhaLocalizacao.setIcon(ContextCompat.getDrawable(requireContext(), R.drawable.ic_minha_localizacao));
        marcadorMinhaLocalizacao.setInfoWindow(null);
        marcadorMinhaLocalizacao.setVisible(false);
        mapView.getOverlays().add(marcadorMinhaLocalizacao);
    }

    private void iniciarLocalizacao() {
        if (ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireContext());

        LocationRequest request = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, 3000)
                .build();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                if (locationResult.getLastLocation() == null) return;
                double lat = locationResult.getLastLocation().getLatitude();
                double lng = locationResult.getLastLocation().getLongitude();

                GeoPoint ponto = new GeoPoint(lat, lng);
                marcadorMinhaLocalizacao.setPosition(ponto);
                marcadorMinhaLocalizacao.setVisible(true);
                mapView.invalidate();

                if (primeiraLocalizacao) {
                    primeiraLocalizacao = false;
                    List<PontoTrajeto> pontos = viewModel.getPontos().getValue();
                    if (pontos == null || pontos.isEmpty()) {
                        mapView.getController().animateTo(ponto);
                        mapView.getController().setZoom(17.0);
                    }
                }
            }
        };

        fusedLocationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper());
    }

    private void desenharTrajeto(List<PontoTrajeto> pontos) {
        if (pontos == null || pontos.isEmpty()) {
            linha.setPoints(new ArrayList<>());
            marcadorInicio.setPosition(new GeoPoint(0.0, 0.0));
            marcadorInicio.setVisible(false);
            mapView.invalidate();
            atualizarResumo(pontos, viewModel.getRastreando().getValue());
            return;
        }

        List<GeoPoint> geoPontos = new ArrayList<>();
        for (PontoTrajeto p : pontos) {
            geoPontos.add(new GeoPoint(p.getLatitude(), p.getLongitude()));
        }

        linha.setPoints(geoPontos);

        marcadorInicio.setPosition(geoPontos.get(0));
        marcadorInicio.setVisible(true);

        if (!viewModel.isJaCentralizou()) {
            viewModel.setJaCentralizou(true);
            mapView.post(this::enquadrarCaminho);
        }

        mapView.invalidate();
        atualizarResumo(pontos, viewModel.getRastreando().getValue());
    }

    private void enquadrarCaminho() {
        List<PontoTrajeto> pontos = viewModel.getPontos().getValue();
        if (pontos == null || pontos.isEmpty()) return;

        List<GeoPoint> geoPontos = new ArrayList<>();
        for (PontoTrajeto p : pontos) {
            geoPontos.add(new GeoPoint(p.getLatitude(), p.getLongitude()));
        }

        try {
            BoundingBox caixa = BoundingBox.fromGeoPoints(geoPontos);
            mapView.zoomToBoundingBox(caixa, true, 64);
            if (mapView.getZoomLevelDouble() > 19) {
                mapView.getController().setZoom(19.0);
            }
        } catch (IllegalArgumentException e) {
            mapView.getController().setCenter(geoPontos.get(geoPontos.size() - 1));
            mapView.getController().setZoom(17.0);
        }
    }

    private void atualizarResumo(List<PontoTrajeto> pontos, Boolean rastreando) {
        boolean ativo = Boolean.TRUE.equals(rastreando);
        int qtd = pontos != null ? pontos.size() : 0;

        float distancia = 0f;
        if (pontos != null && pontos.size() >= 2) {
            for (int i = 0; i < pontos.size() - 1; i++) {
                distancia += pontos.get(i).distanciaAte(pontos.get(i + 1));
            }
        }

        String distanciaTexto;
        if (distancia < 1000) {
            distanciaTexto = String.format(Locale.getDefault(), "%.0f m", distancia);
        } else {
            distanciaTexto = String.format(Locale.getDefault(), "%.1f km", distancia / 1000);
        }

        if (qtd == 0) {
            txtResumo.setText("Nenhum trajeto gravado");
        } else if (ativo) {
            txtResumo.setText("Gravando ao vivo • " + qtd + " pontos • " + distanciaTexto);
        } else {
            txtResumo.setText("Trajeto parado • " + qtd + " pontos • " + distanciaTexto);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        mapView.onResume();
    }

    @Override
    public void onPause() {
        super.onPause();
        viewModel.salvarPosicaoDoMapa(
                mapView.getMapCenter().getLatitude(),
                mapView.getMapCenter().getLongitude(),
                mapView.getZoomLevelDouble());
        mapView.onPause();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (fusedLocationClient != null && locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }
        mapView.onDetach();
    }
}
