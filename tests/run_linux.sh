#!/usr/bin/env bash
# =====================================================================
#  Lance toute la batterie de tests (Linux / macOS).
#  Usage, depuis n'importe ou :   bash tests/run_linux.sh [--full]
#    --full : ajoute le test d'inactivite de 60 s (R8)
#  Les journaux sont enregistres dans tests/results/
# =====================================================================
ARGS=("$@")
cd "$(dirname "$0")/.." || exit 1

if ! command -v javac >/dev/null 2>&1; then
    echo "[ERREUR] javac introuvable : installez un JDK (Java 11 ou plus) puis relancez."
    exit 1
fi

echo "=== Compilation ==="
rm -rf tests/out && mkdir -p tests/out
find src tests -name '*.java' > tests/out/sources.txt
if ! javac -encoding UTF-8 -d tests/out @tests/out/sources.txt; then
    echo "[ERREUR] La compilation a echoue."
    exit 1
fi

JAVA="java -Dfile.encoding=UTF-8 -cp tests/out"
RC=0
step() {
    echo
    echo "################################################################"
    echo "# $1"
    echo "################################################################"
    shift
    "$@" || RC=1
}

step "1/5  Cas limites et erreurs (fichier, reseau, protocole)" $JAVA EdgeCaseTests "${ARGS[@]}"
step "2/5  Charge : 20 clients x 50 requetes"                    $JAVA LoadTest --clients 20 --requests 50 --pool 10
step "3/5  Montee en charge : 100 clients x 20 requetes"         $JAVA LoadTest --clients 100 --requests 20 --pool 10
step "4/5  Capacite : 20 clients connectes en meme temps, pool = 20" \
                                                                 $JAVA LoadTest --clients 20 --requests 10 --hold 7 --pool 20
step "5/5  Limite du pool : 20 clients en meme temps, pool = 10 (10 servis attendus)" \
                                                                 $JAVA LoadTest --clients 20 --requests 10 --hold 7 --pool 10 --expect 10

echo
echo "Journaux enregistres dans : tests/results/"
if [ "$RC" -eq 0 ]; then
    echo "TOUS LES TESTS SONT PASSES"
else
    echo "AU MOINS UN TEST A ECHOUE - voir les lignes [FAIL] / RESULTAT : FAIL ci-dessus"
fi
exit $RC
