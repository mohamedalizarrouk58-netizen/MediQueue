# MediQueue

Simulation pédagogique de gestion d’une file prioritaire en clinique. Toutes les données sont fictives.

## Compilation sous Windows

Depuis PowerShell sur le poste du projet, choisir le JDK 8 installé avant de lancer Maven.

```powershell
cd "$env:USERPROFILE\OneDrive\Desktop\MediQueue"
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\temurin-8"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
java -version
mvn -version
mvn install
```

Les deux commandes de version doivent indiquer Java 8 (`1.8`). Maven compile les quatre modules, lance les tests JUnit et installe les JAR dans son dépôt local.

## Lancement

Depuis la racine du projet, ouvrir un terminal par processus. Attendre « MediQueue prêt » avant de lancer les interfaces.

```powershell
.\scripts\run-server.bat
.\scripts\run-display.bat
.\scripts\run-client.bat
.\scripts\run-lab.bat
```

Le serveur démarre H2, le registre RMI sur 1099 et ActiveMQ sur 61616. Le laboratoire peut démarrer à tout moment avant la première demande d’analyse. Fermer les fenêtres Swing puis utiliser Ctrl+C dans les terminaux du serveur et du laboratoire pour arrêter la démonstration.

Sous Linux ou macOS, définir `JAVA_HOME` vers un JDK 8, puis lancer `mvn install` et utiliser respectivement `sh scripts/run-server.sh`, `sh scripts/run-display.sh`, `sh scripts/run-client.sh` et `sh scripts/run-lab.sh`.

### Équivalents Maven et démonstration console

Depuis la racine, avec le JDK 8 sélectionné dans chaque terminal :

```powershell
mvn -pl clinic-server -am compile exec:exec "-Dexec.mainClass=tn.fss.mediqueue.server.Main"
mvn -pl clinic-display -am compile exec:exec "-Dexec.mainClass=tn.fss.mediqueue.display.Main"
mvn -pl clinic-client -am compile exec:exec "-Dexec.mainClass=tn.fss.mediqueue.client.Main"
```

Pour observer les messages JMS puis jouer le scénario console, utiliser deux autres terminaux. Le scénario ajoute deux patients fictifs et suppose la file et la consultation de médecine générale libres.

```powershell
mvn -pl clinic-client -am compile exec:exec "-Dexec.mainClass=tn.fss.mediqueue.client.console.QueueWatchMain"
mvn -pl clinic-client -am compile exec:exec "-Dexec.mainClass=tn.fss.mediqueue.client.console.ConsoleMain"
```

## Laboratoire

Le laboratoire Windows utilise Python 3.10 **64 bits** et omniORBpy. Si le lanceur signale qu’omniORBpy est introuvable, installer Python 3.10 si nécessaire puis créer l’environnement depuis la racine :

```powershell
py -3.10 -m venv .venv-lab
.\.venv-lab\Scripts\python.exe -m pip install omniorb-py==4.3.0.post5
.\scripts\run-lab.bat
```

Le lanceur détecte cet environnement. Pour utiliser un environnement existant, renseigner `MEDIQUEUE_LAB_PYTHON` avec le chemin de son interpréteur. Les liaisons IDL sont fournies. [Instructions du laboratoire](lab-python/README.md)

## Comptes de démonstration

Le mot de passe commun est `MediQueue-demo8`. Les adresses utilisent le domaine `@mediqueue.test` avec les identifiants `accueil`, `triage`, `medecin`, `pediatre`, `cardiologue` et `admin`. Le compte `medecin` est affecté à la médecine générale.

Pour observer une alerte, connecter le médecin, choisir **Ouvrir un autre poste**, puis connecter l’infirmier dans la nouvelle fenêtre. Trier un patient en priorité 1 en médecine générale. Le médecin reçoit le code rouge et peut appeler le ticket. La salle d’attente affiche alors son numéro.
