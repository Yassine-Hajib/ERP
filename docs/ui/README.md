# ITS ERP — Enterprise UI V3

## Installation rapide (Windows / IntelliJ)
Ce patch est préparé à partir des 18 vues réelles présentes dans ERP_Views.zip.
Il ne contient ni contrôleur Java, ni modèle, ni DAO, ni migration Oracle, ni pom.xml.
Il suppose que le thème AtlantaFX PrimerLight 2.1.0 a déjà été configuré dans MainPanel.

1. Fermer ITS ERP et vérifier `git status --short`. Sauvegarder les changements existants
   avant de remplacer les vues. Par exemple, dans le terminal PowerShell à la racine du dépôt :
   ```powershell
   Compress-Archive -Path .\src\view\* -DestinationPath "$HOME\Downloads\ERP_Views_backup_before_ui_v3.zip"
   ```
   Utiliser un nom de sauvegarde différent si le fichier existe déjà.
2. Vérifier la bonne branche et, si l'état actuel a été enregistré, créer une branche de refonte :
   ```powershell
   git switch -c feature/ui-design
   ```
   Si la version Dashboard n'a pas encore été commitée, sauvegarder ses fichiers séparément
   ou rester sur la branche de travail existante. Ne jamais ajouter db.properties, les logs
   Oracle ou les scripts sys générés par les imports.
3. Placer le ZIP UI V3 dans Downloads, puis l'extraire DANS la racine du projet (ERP).
   ```powershell
   Expand-Archive -Path "$HOME\Downloads\ITS_ERP_Enterprise_UI_V3.zip" -DestinationPath "." -Force
   mvn clean compile
   mvn javafx:run
   ```
4. Le nouveau fichier `src/view/erp-theme.css` est référencé directement depuis les FXML.
   Aucun ajout de dépendance et aucune modification de MainPanel.java ne sont nécessaires.
   Garder les anciennes feuilles style.css, mainpanel.css, analytics.css, login.css et
   erp-shell.css dans le dépôt pour les éventuelles références Java existantes ou le retour arrière.

## Design
- Palette centralisée avec variables JavaFX looked-up colors (-erp-*).
- Sidebar navy, action principale teal, boutons secondaires neutres, actions destructives
  identifiables, états clavier/survol/désactivé.
- Vues Add/Edit : AnchorPane racine conservé, mais ScrollPane ancré aux quatre côtés,
  cartes flexibles FlowPane/VBox/HBox et récapitulatif avec GridPane.
- 4 historiques : BorderPane racine conservé, Pagination redimensionnable, tableau sur
  fond blanc. Le scroll horizontal reste utile pour des colonnes nombreuses.
- Compte, profil, catalogue et login harmonisés.
- Dashboard : même logique de données et même contrôleur ; nouvelle CSS pour KPI,
  graphiques, barres de classement et filtres.
- Les champs calculés restent désactivés/non éditables. Leur contraste est amélioré.
- Les contrôles de saisie et les libellés FXML sont localisés en français. Les titres
  des colonnes créées dans les contrôleurs Java, les messages et les libellés modifiés
  par code peuvent encore être en anglais.
- Aucun nouvel outil de navigation ou de gestion du stock/finance n'est implémenté.
  Les fonctionnalités non intégrées restent désactivées.
- Pas de dépendance d'icônes ni de mode sombre dans ce patch : leur ajout sera une
  étape séparée pour éviter de changer les contrôleurs ou le pom.xml maintenant.

## Tests de régression (données locales de test)
1. Login : compte admin et compte caisse ; ouverture, déconnexion, accès refusés.
2. Dashboard : filtres, actualisation, export CSV.
3. AddSales / AddPurchase : rechercher article et client, sélectionner article/unité/emplacement,
   quantité, prix, ajouter, modifier, supprimer une ligne, effacer la saisie et enregistrer.
4. EditSales / EditPurchase : consulter une transaction depuis l'historique et tester la modification.
5. Add/List/Edit des deux types de retours : vérifier qu'une facture et ses lignes restent cohérentes.
6. Historiques : pagination, consultation d'une facture, défilement des colonnes.
7. Produits : recherche, ajout, modification, désactivation/réactivation.
8. Utilisateurs : création de compte, modification de rôle, profil et mot de passe.
9. Redimensionner la fenêtre : 1350x780, maximisée, puis fenêtre plus petite.
   Vérifier le scroll vertical des formulaires et horizontal des tableaux si nécessaire.
10. Regarder la console pour tout javafx.fxml.LoadException ou avertissement CSS.

## Vérifications réalisées
- 18 documents XML bien formés.
- 367 fx:id conservés avec le même type de composant.
- 164 occurrences de gestionnaires FXML #méthode conservées, y compris les actions anonymes.
- Les types de racine et les fx:controller d'origine restent identiques.
- Les attributs fonctionnels des composants identifiés (disable, editable, visible,
  managed, defaultButton, événements, etc.) sont conservés.
- 16 jetons de couleur centralisés ; vérification structurelle de la feuille CSS.
- Aucune dimension maximale -Infinity et aucune position layoutX/layoutY héritée ne subsistent
  dans les vues de transaction et leurs historiques.

Limite : l'environnement de préparation ne contient pas le runtime JavaFX 25 ni Maven
ni Oracle. Aucun lancement réel de FXMLLoader et aucune capture de rendu n'ont pu être
testés ici ; il faut valider les vues sur le PC Windows. Les sources complètes des
contrôleurs ne sont pas présentes dans l'archive, donc une dépendance particulière à
l'ancien parent ou à un texte de bouton ne peut pas être entièrement exclue.
La conservation des identifiants, types et événements réduit fortement ce risque.
