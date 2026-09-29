#!/usr/bin/env python3
"""
SFE - Afrik Lonnya — Déploiement automatique (build + upload + restart Docker)

Reproduit la séquence manuelle :
  1. mvn clean package              (local)
  2. scp <jar> vps:/var/www/sfe/    (upload)
  3. ssh vps "docker compose ..."   (rebuild + restart)

Usage :
    python deploy.py                     # tout
    python deploy.py --skip-build        # upload + restart seulement
    python deploy.py --skip-upload       # restart seulement (jar déjà en place)
    python deploy.py --follow            # tail les logs après démarrage
    python deploy.py -y                  # aucune confirmation
    python deploy.py --dry-run           # affiche les commandes sans exécuter

Config : constantes CONFIG ci-dessous, surchargeables via variables
d'environnement (SSH_HOST, REMOTE_DIR, JAR_NAME, etc.).
"""

from __future__ import annotations

import argparse
import glob
import os
import shlex
import shutil
import subprocess
import sys
import time
from pathlib import Path

# =====================================================================
# CONFIGURATION (surchargeable par variables d'environnement)
# =====================================================================

CONFIG = {
    "SSH_HOST": os.getenv("SSH_HOST", "vps146-af-devops"),
    "REMOTE_DIR": os.getenv("REMOTE_DIR", "/var/www/sfe"),
    "JAR_NAME": os.getenv("JAR_NAME", "afriklonnya-sfe-backend-1.0.0.jar"),
    "COMPOSE_FILE": os.getenv("COMPOSE_FILE", "docker-compose.production.yml"),
    "SERVICE_NAME": os.getenv("SERVICE_NAME", "app-sfe-backend"),
    "CONTAINER_NAME": os.getenv("CONTAINER_NAME", "app-sfe-backend"),
    "PROJECT_DIR": os.getenv("PROJECT_DIR", "."),
    "TARGET_DIR": os.getenv("TARGET_DIR", "target"),
}

# =====================================================================
# AFFICHAGE (couleurs ANSI, activées aussi sous Windows)
# =====================================================================

class C:
    RESET = "\033[0m"
    BOLD = "\033[1m"
    DIM = "\033[2m"
    RED = "\033[91m"
    GREEN = "\033[92m"
    YELLOW = "\033[93m"
    BLUE = "\033[94m"
    CYAN = "\033[96m"


def _enable_windows_ansi() -> None:
    """Active les séquences ANSI dans la console Windows (cmd/PowerShell)."""
    if os.name != "nt":
        return
    try:
        import ctypes
        kernel32 = ctypes.windll.kernel32
        # STD_OUTPUT_HANDLE = -11, ENABLE_VIRTUAL_TERMINAL_PROCESSING = 0x0004
        kernel32.SetConsoleMode(kernel32.GetStdHandle(-11), 7)
    except Exception:
        pass


_enable_windows_ansi()
USE_COLOR = True


def c(text: str, color: str) -> str:
    return f"{color}{text}{C.RESET}" if USE_COLOR else text


def banner(title: str) -> None:
    line = "═" * 70
    print()
    print(c(line, C.CYAN))
    print(c(f"  {title}", C.BOLD + C.CYAN))
    print(c(line, C.CYAN))


def step(num: int, total: int, text: str) -> None:
    print()
    print(c(f"[{num}/{total}] {text}", C.BOLD + C.BLUE))


def ok(text: str) -> None:
    print(c(f"  ✓ {text}", C.GREEN))


def warn(text: str) -> None:
    print(c(f"  ⚠ {text}", C.YELLOW))


def err(text: str) -> None:
    print(c(f"  ✗ {text}", C.RED), file=sys.stderr)


def info(text: str) -> None:
    print(c(f"  · {text}", C.DIM))


# =====================================================================
# RÉSOLUTION D'OUTILS (Windows-friendly : mvn → mvn.cmd)
# =====================================================================

def resolve_tool(name: str) -> str:
    """
    Résout un exécutable sur le PATH.
    Sous Windows, teste les extensions .cmd, .bat, .exe, .ps1.
    Retourne le chemin absolu si trouvé, sinon le nom d'origine.
    """
    found = shutil.which(name)
    if found:
        return found

    if os.name == "nt":
        for ext in (".cmd", ".bat", ".exe", ".ps1"):
            found = shutil.which(name + ext)
            if found:
                return found

    return name


def ensure_maven_in_path() -> None:
    """
    Si mvn n'est pas trouvé, tente d'ajouter les emplacements Maven
    courants (Windows et Unix) au PATH de la session Python.
    """
    if shutil.which("mvn") or (os.name == "nt" and shutil.which("mvn.cmd")):
        return

    candidates: list[str] = []

    if os.name == "nt":
        candidates += [
            r"C:\Program Files\Apache\maven\bin",
            r"C:\Program Files\apache-maven-3.9.9\bin",
            r"C:\Program Files\apache-maven-3.9.6\bin",
            r"C:\Program Files\apache-maven-3.8.8\bin",
            r"C:\apache-maven\bin",
            r"C:\tools\apache-maven\bin",
            r"C:\ProgramData\chocolatey\bin",
        ]
        # Scoop (utilisateur courant)
        candidates += glob.glob(r"C:\Users\*\scoop\apps\maven\current\bin")
        # Installation manuelle dans le profil
        candidates += glob.glob(r"C:\Users\*\apache-maven-*\bin")
    else:
        candidates += [
            "/opt/apache-maven/bin",
            "/usr/local/apache-maven/bin",
            "/usr/share/maven/bin",
        ]

    for path in candidates:
        exe = os.path.join(path, "mvn.cmd" if os.name == "nt" else "mvn")
        if os.path.exists(exe):
            os.environ["PATH"] = path + os.pathsep + os.environ.get("PATH", "")
            info(f"Maven ajouté au PATH : {path}")
            return


# =====================================================================
# EXÉCUTION DE COMMANDES
# =====================================================================

def run(
    cmd: list[str],
    *,
    description: str = "",
    check: bool = True,
    cwd: str | Path | None = None,
    capture: bool = False,
    dry_run: bool = False,
    timeout: int | None = None,
) -> subprocess.CompletedProcess:
    if description:
        info(description)

    resolved_cmd = [resolve_tool(cmd[0])] + list(cmd[1:])
    printable = " ".join(shlex.quote(str(x)) for x in resolved_cmd)
    print(c(f"    $ {printable}", C.DIM))

    if dry_run:
        return subprocess.CompletedProcess(resolved_cmd, 0, "", "")

    try:
        result = subprocess.run(
            resolved_cmd,
            cwd=str(cwd) if cwd else None,
            check=False,
            text=True,
            capture_output=capture,
            timeout=timeout,
            shell=False,
        )
    except FileNotFoundError as e:
        err(f"Commande introuvable : {resolved_cmd[0]} ({e})")
        sys.exit(2)
    except subprocess.TimeoutExpired:
        err(f"Timeout après {timeout}s : {printable}")
        sys.exit(3)

    if check and result.returncode != 0:
        err(f"Échec (code {result.returncode}) : {printable}")
        if capture and result.stderr:
            print(c(result.stderr, C.RED), file=sys.stderr)
        sys.exit(result.returncode)

    return result


def ssh(remote_cmd: str, *, check: bool = True, capture: bool = False,
        dry_run: bool = False) -> subprocess.CompletedProcess:
    return run(
        ["ssh", CONFIG["SSH_HOST"], remote_cmd],
        check=check, capture=capture, dry_run=dry_run,
    )


def ssh_bash(remote_cmd: str, *, check: bool = True, capture: bool = False,
             dry_run: bool = False) -> subprocess.CompletedProcess:
    """Lance une commande via bash -lc pour bénéficier du PATH complet côté serveur."""
    return ssh(f"bash -lc {shlex.quote(remote_cmd)}",
               check=check, capture=capture, dry_run=dry_run)


# =====================================================================
# ÉTAPES
# =====================================================================

def check_prerequisites(dry_run: bool = False) -> None:
    """Vérifie que mvn, ssh, scp sont disponibles et que pom.xml existe."""
    print()
    info("Vérification des prérequis locaux...")

    ensure_maven_in_path()

    for tool in ("mvn", "ssh", "scp"):
        resolved = resolve_tool(tool)
        # Vérification finale : le tool est-il résoluble ?
        if resolved == tool and shutil.which(tool) is None:
            if os.name == "nt":
                # Dernier recours : tester les extensions
                for ext in (".cmd", ".bat", ".exe"):
                    candidate = shutil.which(tool + ext)
                    if candidate:
                        resolved = candidate
                        break
            if resolved == tool:
                err(f"{tool} introuvable dans le PATH")
                sys.exit(2)

        try:
            r = subprocess.run(
                [resolved, "-version"],
                capture_output=True, text=True, timeout=10,
            )
            # ssh retourne parfois 1 sur -version, on ne considère pas ça bloquant
            if tool == "ssh":
                ok(f"{tool} présent → {resolved}")
            elif r.returncode == 0:
                ok(f"{tool} présent → {resolved}")
            else:
                warn(f"{tool} : code retour {r.returncode} ({resolved})")
        except FileNotFoundError:
            err(f"{tool} introuvable : {resolved}")
            sys.exit(2)
        except subprocess.TimeoutExpired:
            warn(f"{tool} : timeout lors du -version")

    pom = Path(CONFIG["PROJECT_DIR"]) / "pom.xml"
    if not pom.exists():
        err(f"pom.xml introuvable dans {pom.absolute()}")
        sys.exit(2)
    ok(f"pom.xml trouvé : {pom.absolute()}")


def build_jar(dry_run: bool = False) -> Path:
    """Exécute mvn clean package et retourne le chemin du jar produit."""
    run(
        ["mvn", "clean", "package"],
        description="Compilation Maven (clean + package)...",
        cwd=CONFIG["PROJECT_DIR"],
        dry_run=dry_run,
        timeout=900,
    )
    jar_path = Path(CONFIG["PROJECT_DIR"]) / CONFIG["TARGET_DIR"] / CONFIG["JAR_NAME"]
    if not dry_run and not jar_path.exists():
        err(f"Jar introuvable après build : {jar_path}")
        sys.exit(3)
    if not dry_run:
        size_mb = jar_path.stat().st_size / (1024 * 1024)
        ok(f"Jar produit : {jar_path.name} ({size_mb:.1f} Mo)")
    return jar_path


def upload_jar(jar_path: Path, dry_run: bool = False) -> None:
    """scp le jar vers le serveur distant."""
    remote_target = f"{CONFIG['SSH_HOST']}:{CONFIG['REMOTE_DIR']}/"
    run(
        ["scp", str(jar_path), remote_target],
        description=f"Upload de {jar_path.name} vers {CONFIG['REMOTE_DIR']}...",
        dry_run=dry_run,
        timeout=600,
    )
    ok("Upload terminé")


def verify_remote_jar(dry_run: bool = False) -> None:
    """Vérifie que le jar est bien présent côté serveur."""
    r = ssh(
        f"ls -lh {shlex.quote(CONFIG['REMOTE_DIR'] + '/' + CONFIG['JAR_NAME'])}",
        capture=True, dry_run=dry_run,
    )
    if not dry_run and r.stdout:
        info(r.stdout.strip())


def restart_stack(dry_run: bool = False, no_cache: bool = True) -> None:
    """Redémarre la stack Docker : down -v, build [--no-cache] <service>, up -d."""
    remote_dir = CONFIG["REMOTE_DIR"]
    compose = CONFIG["COMPOSE_FILE"]
    service = CONFIG["SERVICE_NAME"]

    # 1) down -v
    ssh_bash(
        f"cd {shlex.quote(remote_dir)} && "
        f"docker compose -f {shlex.quote(compose)} down -v",
        dry_run=dry_run,
    )

    # 2) build
    build_cmd = f"docker compose -f {shlex.quote(compose)} build"
    if no_cache:
        build_cmd += " --no-cache"
    build_cmd += f" {shlex.quote(service)}"
    ssh_bash(
        f"cd {shlex.quote(remote_dir)} && {build_cmd}",
        dry_run=dry_run,
    )

    # 3) up -d
    ssh_bash(
        f"cd {shlex.quote(remote_dir)} && "
        f"docker compose -f {shlex.quote(compose)} up -d",
        dry_run=dry_run,
    )
    ok("Stack redémarrée")


def wait_for_container(dry_run: bool = False, timeout: int = 60) -> bool:
    """Attend que le conteneur soit 'running' (poll toutes les 2s)."""
    if dry_run:
        return True
    print()
    info(f"Attente de l'état 'running' du conteneur ({timeout}s max)...")
    deadline = time.time() + timeout
    while time.time() < deadline:
        r = ssh(
            f"docker inspect -f '{{{{.State.Status}}}}' "
            f"{shlex.quote(CONFIG['CONTAINER_NAME'])}",
            capture=True, check=False,
        )
        status = (r.stdout or "").strip()
        if status == "running":
            ok("Conteneur 'running'")
            return True
        time.sleep(2)
    warn(f"Conteneur non 'running' après {timeout}s")
    return False


def print_last_logs(dry_run: bool = False, lines: int = 30) -> None:
    """Affiche les dernières lignes des logs du conteneur."""
    if dry_run:
        return
    print()
    info(f"Dernières {lines} lignes des logs :")
    r = ssh(
        f"docker logs --tail {lines} {shlex.quote(CONFIG['CONTAINER_NAME'])}",
        capture=True, check=False,
    )
    if r.stdout:
        for line in r.stdout.splitlines():
            print(c(f"  │ {line}", C.DIM))


def follow_logs(dry_run: bool = False) -> None:
    """Tail -f les logs (Ctrl+C pour quitter)."""
    if dry_run:
        return
    print()
    info("Suivi des logs en temps réel — Ctrl+C pour quitter")
    try:
        subprocess.run(
            ["ssh", CONFIG["SSH_HOST"],
             f"docker logs -f {shlex.quote(CONFIG['CONTAINER_NAME'])}"],
            check=False,
        )
    except KeyboardInterrupt:
        print()
        info("Suivi terminé")


# =====================================================================
# MAIN
# =====================================================================

def parse_args() -> argparse.Namespace:
    p = argparse.ArgumentParser(
        description="Déploiement automatique SFE Afrik Lonnya",
        formatter_class=argparse.RawDescriptionHelpFormatter,
    )
    p.add_argument("--skip-build", action="store_true",
                   help="Ne pas recompiler le jar")
    p.add_argument("--skip-upload", action="store_true",
                   help="Ne pas uploader (utiliser le jar déjà sur le serveur)")
    p.add_argument("--skip-restart", action="store_true",
                   help="Ne pas redémarrer la stack Docker")
    p.add_argument("--no-cache", action="store_true", default=True,
                   help="Forcer --no-cache sur le build Docker (défaut : activé)")
    p.add_argument("--follow", "-f", action="store_true",
                   help="Suivre les logs après déploiement")
    p.add_argument("--yes", "-y", action="store_true",
                   help="Aucune confirmation interactive")
    p.add_argument("--dry-run", action="store_true",
                   help="Afficher les commandes sans les exécuter")
    return p.parse_args()


def confirm_or_exit(args: argparse.Namespace) -> None:
    if args.yes or args.dry_run:
        return
    print()
    print(c("Cible   : ", C.BOLD) + CONFIG["SSH_HOST"])
    print(c("Remote  : ", C.BOLD) + CONFIG["REMOTE_DIR"])
    print(c("Service : ", C.BOLD) + CONFIG["SERVICE_NAME"])
    print()
    answer = input(c("Continuer le déploiement ? [y/N] ", C.YELLOW)).strip().lower()
    if answer not in ("y", "yes", "o", "oui"):
        print(c("Annulé.", C.RED))
        sys.exit(0)


def main() -> int:
    args = parse_args()
    start = time.time()

    banner("SFE - Afrik Lonnya  ·  Déploiement automatique")
    print(f"  {c('Hôte SSH', C.DIM)}            : {CONFIG['SSH_HOST']}")
    print(f"  {c('Répertoire distant', C.DIM)}  : {CONFIG['REMOTE_DIR']}")
    print(f"  {c('Fichier compose', C.DIM)}     : {CONFIG['COMPOSE_FILE']}")
    print(f"  {c('Service', C.DIM)}             : {CONFIG['SERVICE_NAME']}")
    print(f"  {c('Jar', C.DIM)}                 : {CONFIG['JAR_NAME']}")

    confirm_or_exit(args)

    # Étapes actives
    total = 0
    if not args.skip_build:    total += 1
    if not args.skip_upload:   total += 1
    if not args.skip_restart:  total += 1
    if total == 0:
        err("Toutes les étapes sont désactivées (--skip-build --skip-upload --skip-restart)")
        return 1

    current = 0

    # --- Prérequis ---
    check_prerequisites(dry_run=args.dry_run)

    jar_path = Path(CONFIG["PROJECT_DIR"]) / CONFIG["TARGET_DIR"] / CONFIG["JAR_NAME"]

    # --- 1) BUILD ---
    if not args.skip_build:
        current += 1
        step(current, total, "Compilation Maven")
        jar_path = build_jar(dry_run=args.dry_run)
    else:
        info("Build ignoré (--skip-build)")

    # --- 2) UPLOAD ---
    if not args.skip_upload:
        current += 1
        step(current, total, "Upload du jar vers le serveur")
        if not args.dry_run and not jar_path.exists():
            err(f"Jar local introuvable : {jar_path.absolute()}")
            err("Lancez sans --skip-build pour le compiler.")
            return 1
        upload_jar(jar_path, dry_run=args.dry_run)
        verify_remote_jar(dry_run=args.dry_run)
    else:
        info("Upload ignoré (--skip-upload)")

    # --- 3) RESTART ---
    if not args.skip_restart:
        current += 1
        step(current, total, "Redémarrage de la stack Docker")
        restart_stack(dry_run=args.dry_run, no_cache=args.no_cache)
        wait_for_container(dry_run=args.dry_run, timeout=60)
        print_last_logs(dry_run=args.dry_run, lines=30)
    else:
        info("Restart ignoré (--skip-restart)")

    # --- RÉSUMÉ ---
    elapsed = time.time() - start
    banner("Déploiement terminé")
    print(c(f"  Durée totale : {elapsed:.1f}s", C.GREEN))
    print()
    info(f"Pour voir les logs : ssh {CONFIG['SSH_HOST']} "
         f"\"docker logs -f {CONFIG['CONTAINER_NAME']}\"")

    # --- FOLLOW (optionnel) ---
    if args.follow and not args.dry_run:
        follow_logs()

    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        print()
        print(c("Interrompu par l'utilisateur.", C.YELLOW))
        sys.exit(130)
