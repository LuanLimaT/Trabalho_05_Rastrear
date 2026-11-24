package br.edu.ifto.rastreador.model;

import android.location.Location;

public class PontoTrajeto {

    private final double latitude;
    private final double longitude;
    private final long dataHora;

    public PontoTrajeto(double latitude, double longitude, long dataHora) {
        this.latitude = latitude;
        this.longitude = longitude;
        this.dataHora = dataHora;
    }

    public float distanciaAte(PontoTrajeto outro) {
        float[] resultado = new float[1];
        Location.distanceBetween(latitude, longitude,
                outro.latitude, outro.longitude, resultado);
        return resultado[0];
    }

    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public long getDataHora() { return dataHora; }
}
