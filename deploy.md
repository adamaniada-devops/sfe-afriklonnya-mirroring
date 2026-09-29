# Déploiement complet (build + upload + restart)
python deploy.py

# En sautant la confirmation
python deploy.py -y

# Suivre les logs après démarrage
python deploy.py -y --follow

# Jar déjà compilé et uploadé, juste redémarrer
python deploy.py --skip-build --skip-upload

# Vérifier ce que le script ferait sans rien toucher
python deploy.py --dry-run

# Voir toutes les options
python deploy.py --help
