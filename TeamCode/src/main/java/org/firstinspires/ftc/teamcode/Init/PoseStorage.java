package org.firstinspires.ftc.teamcode.Init;

/**
 * Pasa la posición del robot, la de la Hive y el ángulo de la torreta del autónomo al TeleOp.
 *
 * Los campos "static" se conservan entre OpModes mientras la app del Control Hub siga abierta.
 * El autónomo los guarda en cada vuelta; el TeleOp los usa UNA sola vez (al dar START) y solo si
 * son recientes. Si no hay datos (por ejemplo, el TeleOp se corre sin autónomo antes), el TeleOp
 * arranca como siempre: robot en su marca viendo la Hive y torreta al frente.
 */
public final class PoseStorage {

    /** Después de este tiempo sin actualizarse, los datos se consideran viejos y no se usan. */
    public static final long MAX_AGE_MS = 3 * 60 * 1000;

    public static double x, y, headingDeg;       // pulgadas / grados (marco del inicio del autónomo)
    public static double goalX, goalY;           // pulgadas, mismo marco
    public static double turretDeg;              // ángulo de la torreta respecto al frente
    private static long savedAtMs = 0;
    private static boolean valid = false;

    private PoseStorage() { }

    public static void save(double x, double y, double headingDeg,
                            double goalX, double goalY, double turretDeg) {
        PoseStorage.x = x;
        PoseStorage.y = y;
        PoseStorage.headingDeg = headingDeg;
        PoseStorage.goalX = goalX;
        PoseStorage.goalY = goalY;
        PoseStorage.turretDeg = turretDeg;
        savedAtMs = System.currentTimeMillis();
        valid = true;
    }

    /** true si hay datos del autónomo recientes y sin usar. */
    public static boolean hasFresh() {
        return valid && System.currentTimeMillis() - savedAtMs < MAX_AGE_MS;
    }

    /** Marca los datos como usados (el siguiente TeleOp ya no los toma). */
    public static void consume() {
        valid = false;
    }
}
