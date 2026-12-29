package com.hospital.harmonia.controller;

import com.hospital.harmonia.App;
import com.hospital.harmonia.model.User;
import com.hospital.harmonia.util.SessionManager;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

import java.io.File;
import java.net.URL;
import java.util.ResourceBundle;

/**
 * Read-only account info screen, open to every logged-in user (no role
 * check -- see HubController.onPreferences). Used to also let the user
 * change their own profile picture here (Escolher imagem.../Salvar); that
 * was removed in dez/2026 since accounts belong to a hospital sector, not
 * an individual -- the CIAU admin now changes a profile picture for any
 * account from Gerenciar Usuários instead (see
 * UserManagementController.onChangePhoto). Nothing on this screen is
 * editable anymore, so there's no Salvar button.
 */
public class PreferencesController implements Initializable {

    @FXML private ImageView profileImagePreview;
    @FXML private Label userInfoLabel;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        User user = SessionManager.getLoggedInUser();
        userInfoLabel.setText(user.getUsername() + " - Perfil " + user.getRole());

        if (user.getProfilePicturePath() != null) {
            File photo = new File(user.getProfilePicturePath());
            if (photo.exists()) {
                profileImagePreview.setImage(new Image(photo.toURI().toString()));
            }
        }
    }

    @FXML
    private void onBack() {
        App.backToHub();
    }
}
