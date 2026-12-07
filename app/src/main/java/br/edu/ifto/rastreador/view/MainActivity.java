package br.edu.ifto.rastreador.view;

import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import br.edu.ifto.rastreador.R;

// Contem a Toolbar no topo e o BottomNavigationView embaixo.
public class MainActivity extends AppCompatActivity {

    private NavController navController;
    private AppBarConfiguration appBarConfiguration;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // EdgeToEdge: desenha atras da barra de status e de navegacao (visual moderno).
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        // Ajusta o padding para o conteudo nao ficar atras das barras do sistema.
        // O bottom e 0 porque o BottomNavigationView ja cuida do espaco inferior.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);
            return insets;
        });

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        // NavHostFragment e a area onde os Fragments aparecem.
        // O NavController decide qual Fragment esta visivel.
        NavHostFragment navHostFragment = (NavHostFragment)
                getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment);
        navController = navHostFragment.getNavController();

        // Declara as duas telas como "destinos de topo" para nao mostrar seta de voltar.
        appBarConfiguration = new AppBarConfiguration.Builder(
                R.id.rastreamentoFragment, R.id.mapaFragment).build();
        NavigationUI.setupActionBarWithNavController(this, navController, appBarConfiguration);

        BottomNavigationView bottomNav = findViewById(R.id.bottom_nav);
        // Navegacao manual em vez de usar setupWithNavController() padrao.
        // Motivo: controlar as NavOptions para evitar acumular Fragments na pilha, o que causaria vazamento de memoria pelo MapView.
        bottomNav.setOnItemSelectedListener(item -> {
            int destino = item.getItemId();
            // Se ja esta na tela, nao faz nada (evita recriar o Fragment a toa).
            if (navController.getCurrentDestination() != null
                    && navController.getCurrentDestination().getId() == destino) {
                return true;
            }
            NavOptions opcoes = new NavOptions.Builder()
                    .setLaunchSingleTop(true)
                    .setPopUpTo(R.id.rastreamentoFragment, false)
                    .build();
            navController.navigate(destino, null, opcoes);
            return true;
        });

        // Sincroniza o item selecionado na barra inferior quando o usuario navega por outros meios (ex: botao voltar do sistema).
        navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
            int id = destination.getId();
            if (id == R.id.rastreamentoFragment) {
                bottomNav.getMenu().findItem(R.id.rastreamentoFragment).setChecked(true);
            } else if (id == R.id.mapaFragment) {
                bottomNav.getMenu().findItem(R.id.mapaFragment).setChecked(true);
            }
        });
    }

    @Override
    public boolean onSupportNavigateUp() {
        // Permite que o botao "voltar" da Toolbar funcione com o Navigation Component.
        return NavigationUI.navigateUp(navController, appBarConfiguration)
                || super.onSupportNavigateUp();
    }
}
