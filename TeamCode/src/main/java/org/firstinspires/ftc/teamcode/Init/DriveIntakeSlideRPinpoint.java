package org.firstinspires.ftc.teamcode.Init;

import com.qualcomm.hardware.gobilda.GoBildaPinpointDriver;
import com.qualcomm.hardware.limelightvision.LLResult;
import com.qualcomm.hardware.limelightvision.LLResultTypes;
import com.qualcomm.hardware.limelightvision.Limelight3A;
import com.qualcomm.hardware.rev.RevHubOrientationOnRobot;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.IMU;
import com.qualcomm.robotcore.hardware.VoltageSensor;
import com.qualcomm.robotcore.util.ElapsedTime;
import com.qualcomm.hardware.lynx.LynxModule;

import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.AngularVelocity;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Pose2D;
import org.firstinspires.ftc.robotcore.external.navigation.YawPitchRollAngles;

import java.util.List;

@TeleOp(name = "LimelightTurretR_Pinpoint", group = "TeleOp")
public class DriveIntakeSlideRPinpoint extends LinearOpMode {

    // Heading (grados) con el que el robot arranca el TeleOp, respecto al frente del campo.
    // Si siempre arranca mirando al frente del campo, déjalo en 0.
    private static final double START_HEADING_DEG = 0.0;

    // El robot arranca VIENDO el gol de frente (Loading Zone rojo, hacia la Hive roja), así que
    // desde el inicio se sabe dónde está: justo enfrente, con la torreta al frente (0°).
    // Con eso y el IMU, la torreta apunta al gol aunque la cámara todavía no vea el tag.
    // Sin odometría, el IMU solo compensa los GIROS: si el robot se traslada, la dirección real
    // al gol cambia y eso lo corrige la cámara en cuanto ve el tag.
    private static final double START_GOAL_TURRET_ANGLE_DEG = 0.0;

    // ===== Odometría (goBILDA Pinpoint) =====
    // Si en la configuración del robot hay un "goBILDA Pinpoint" llamado "pinpoint", la torreta
    // apunta por geometría: sabe dónde está el robot y dónde está el gol, y calcula el ángulo en
    // cada vuelta del loop, también al desplazarse. Si no lo encuentra, funciona como antes
    // (IMU + Limelight). Con odometría la cámara NO interviene, salvo que se prenda la corrección
    // con el stick izquierdo (botón) del gamepad 2.
    //
    // Coordenadas respecto a la posición de ARRANQUE (Loading Zone rojo, viendo la Hive):
    // X = hacia el frente del robot al arrancar, Y = hacia su izquierda, en pulgadas.
    private static final double GOAL_X_IN = 70.0;   // medido: 70" del centro del robot, por el piso
    private static final double GOAL_Y_IN = 0.0;    // 0 = el gol queda justo enfrente al arrancar
    // Dónde está el eje de la torreta respecto al centro de seguimiento del Pinpoint (pulgadas).
    private static final double TURRET_OFFSET_X_IN = 0.0;  // + hacia el frente
    private static final double TURRET_OFFSET_Y_IN = 0.0;  // + hacia la izquierda
    // Medidas de los pods (milímetros), según goBILDA:
    // X_POD = qué tan a la IZQUIERDA (+) o derecha (-) del centro está el pod que mide adelante/atrás.
    // Y_POD = qué tan ADELANTE (+) o atrás (-) del centro está el pod que mide los lados.
    // Medido: el pod de adelante/atrás está a 5.5" (139.7 mm) del centro hacia un lado, y el de
    // los lados a 5 cm hacia adelante/atrás. Los SIGNOS son una suposición a partir de la foto:
    // se confirman girando el robot 180° sobre su eje (ver telemetría "Odometría X / Y"):
    // - si Y se va ~20" -> invierte el signo de X_POD_OFFSET_MM;
    // - si X se va ~8"  -> invierte el signo de Y_POD_OFFSET_MM.
    private static final double X_POD_OFFSET_MM = 139.7;
    private static final double Y_POD_OFFSET_MM = -50.0;
    // Los pods de la foto parecen swingarm. Si fueran 4-bar, cambia a goBILDA_4_BAR_POD.
    // Prueba: empuja el robot exactamente 24" (una loseta): X debe marcar ~24. Si marca ~16 o ~36,
    // el tipo de pod está mal.
    private static final GoBildaPinpointDriver.GoBildaOdometryPods POD_TYPE =
            GoBildaPinpointDriver.GoBildaOdometryPods.goBILDA_SWINGARM_POD;
    // Si al empujar el robot hacia adelante X baja, invierte X; si al empujarlo a la izquierda Y
    // baja, invierte Y.
    private static final GoBildaPinpointDriver.EncoderDirection X_POD_DIRECTION =
            GoBildaPinpointDriver.EncoderDirection.FORWARD;
    private static final GoBildaPinpointDriver.EncoderDirection Y_POD_DIRECTION =
            GoBildaPinpointDriver.EncoderDirection.FORWARD;

    private GoBildaPinpointDriver pinpoint; // null si no está configurado
    private double odomX = 0.0, odomY = 0.0, odomHeadingDeg = 0.0, odomGoalDistIn = 0.0;
    private double odomTargetDeg = 0.0;        // ángulo de torreta hacia el gol según odometría
    private double lastOdomTargetDeg = 0.0;
    private boolean odomTargetInit = false;
    private final ElapsedTime odomRateTimer = new ElapsedTime();
    // Corrección que aprende la Limelight: diferencia entre lo que ve la cámara y lo que calcula la
    // odometría. Absorbe el error de GOAL_X_IN/GOAL_Y_IN y lo que la odometría se va desviando.
    private double visionOffsetDeg = 0.0;
    // APAGADA por defecto: con odometría la torreta apunta solo por geometría. Si la cámara
    // corrige, al mover un tag (o ver uno equivocado) la torreta lo sigue aunque el robot no se
    // mueva. Se prende/apaga con el botón del stick izquierdo del gamepad 2 (presionar el stick),
    // por si la odometría se desvía durante el match.
    private boolean visionCorrectionEnabled = false;
    private boolean lastVisionToggle = false;
    private static final double VISION_OFFSET_GAIN = 0.10;  // qué tanto corrige con cada frame
    private static final double VISION_OFFSET_MAX_DEG = 25.0;
    // La cámara solo corrige con el robot estable: girando rápido, cualquier error en la latencia
    // se vuelve grados de error y se "aprendía" como si fuera corrección real, mandando la
    // torreta de lado en los movimientos bruscos.
    private static final double VISION_LEARN_MAX_YAW_RATE = 60.0;    // °/s de giro del chasis
    private static final double VISION_LEARN_MAX_TURRET_RATE = 120.0; // °/s de giro de la torreta
    // Si lo que ve la cámara difiere más que esto de lo esperado, se ignora (tag de pared,
    // detección falsa). Los tags de pared suelen quedar mucho más lejos que esto.
    private static final double VISION_GATE_DEG = 30.0;

    // true: resetea el yaw del IMU en init (el robot debe arrancar mirando al frente del campo).
    // false: conserva el yaw que dejó el autónomo.
    private static final boolean RESET_YAW_ON_INIT = true;

    private static final double SHOOT_SPEED_SCALE = 0.45; // velocidad del chasis con right_bumper (gamepad 1)

    // Visión e IMU
    Limelight3A limelight;
    IMU imu;

    // SubSistemas
    private DcMotorEx shooter;
    private DcMotorEx turret;
    // mI1/mI2 (motores del intake) ahora viven en Robot, como robot.mI1 / robot.mI2.
    private VoltageSensor batteryVoltageSensor;

    // Tolerancia de RPM para disparo
    private static final double RPM_TOLERANCE = 25.0;

    // Configuración Torreta
    // Motor de la torreta: goBILDA 5203 de 1150 RPM (5.2:1) = 145.1 ticks por vuelta de su eje,
    // con engranes 120T (torreta) / 24T (piñón) = 5:1. Comprobado a mano con TurretEncoderTest
    // (media vuelta midió 330 ticks; el valor teórico es 362.75, la diferencia es el error de
    // girarla a mano).
    // Antes se suponía el motor de 312 RPM (537.7 ticks/vuelta): 7.47 ticks/°, ~4 veces más de lo
    // real. El código creía que la torreta había girado 44° cuando iban 180°, por eso no
    // funcionaban el límite, el desenredado ni la vuelta por el otro lado, y todo lo que mezclaba
    // grados de la torreta con grados reales (cámara, IMU, odometría) estaba desfasado.
    private static final double TURRET_MOTOR_TICKS_PER_REV = 145.1;
    private static final double TURRET_GEAR_RATIO = 120.0 / 24.0;
    private static final double TICKS_PER_DEGREE =
            TURRET_MOTOR_TICKS_PER_REV * TURRET_GEAR_RATIO / 360.0; // ≈ 2.02 ticks por grado

    // Los cables aguantan ~340° hacia cada lado, partiendo con la torreta AL FRENTE (que es donde
    // se pone el cero al dar INIT). El máximo deja 10° de margen.
    // Orden obligatorio: AUTO_AIM_LIMIT_DEG < UNWIND_THRESHOLD_DEG < MAX_TURRET_ANGLE_DEG.
    // El máximo corta la potencia; si el desenredado quedara por encima del máximo, la torreta
    // nunca llegaría a él y jamás se activaría.
    private static final double MAX_TURRET_ANGLE_DEG = 330.0;
    private static final double MIN_TURRET_ANGLE_DEG = -330.0;
    private static final double MAX_TURRET_TICKS = MAX_TURRET_ANGLE_DEG * TICKS_PER_DEGREE;
    private static final double MIN_TURRET_TICKS = MIN_TURRET_ANGLE_DEG * TICKS_PER_DEGREE;

    // Tope de potencia del apuntado. Con 0.75 la torreta solo podía girar a ~280 °/s, menos de lo
    // que gira el chasis en un giro brusco, así que el tag se salía de la cámara sí o sí.
    private static final double MAX_TURRET_POWER = 1.0;
    // Cuánto puede cambiar la corrección de la torreta por segundo. Con 4.0 tardaba ~150 ms en
    // subir a 0.6 y la torreta reaccionaba tarde al trasladarse el robot. Con 15 llega en ~40 ms.
    // Ajustable en vivo ("Rampa torreta"): si vuelve lo brusco, bájala; para probar sin rampa,
    // súbela mucho. Muy baja mete retraso al lazo y puede hacerlo oscilar.
    private double turretSlewPerSec = 15.0;
    private double lastTurretPower = 0.0;
    private final ElapsedTime turretStartTimer = new ElapsedTime();
    private static final double TURRET_START_POWER = 0.3;  // tope al dar Start
    private static final double TURRET_SOFT_START_S = 1.0; // segundos para llegar al tope normal
    private final ElapsedTime turretSlewTimer = new ElapsedTime();
    // Potencia mínima para vencer la fricción (engranes cónicos + reducción 5:1). Ajustable en vivo:
    // si la torreta pega un jalón seco al empezar a corregir, bájala.
    private double minTurretPower = 0.045;
    private static final double MANUAL_TURRET_POWER_SCALE = 0.30;
    private static final double MANUAL_OVERRIDE_DEADZONE = 0.10;

    // Límite suave del auto-aim: si el objetivo queda más allá, la torreta se queda en el límite
    // (sin desenredar) y la telemetría pide girar el chasis. Evita el ciclo apuntar -> desenredar -> apuntar.
    private static final double AUTO_AIM_LIMIT_DEG = 300.0;

    // Desenredado de cables (seguridad): solo se activa si la torreta pasa del límite suave
    // (inercia o tras el control manual). Vuelve hacia el centro hasta quedar cerca de 0°.
    private static final double UNWIND_THRESHOLD_DEG = 320.0;
    private static final double UNWIND_EXIT_DEG = 10.0;
    private static final double UNWIND_MAX_POWER = 0.40;
    private static final double UNWIND_KP = 0.02;
    private static final double SWEEP_POWER = 0.12; // despacio, para que la cámara alcance a ver el tag

    // Centrado con dpad_down (gamepad 2): control proporcional para no oscilar
    private static final double CENTER_KP = 0.02;
    private static final double CENTER_MAX_POWER = 0.40;
    private static final double CENTER_TOLERANCE_DEG = 1.0;

    // Error de apuntado que ya se considera "centrado". Si queda muy chico, la torreta no deja
    // de corregir de un lado a otro buscando una precisión que la mecánica no da.
    private static final double DEADZONE_TX = 1.50;
    // ===== Objetivo respecto al CAMPO =====
    // El objetivo se guarda como "hacia dónde está el gol en la cancha" y se traduce a ángulo de
    // torreta en cada vuelta con el IMU, que se lee al ritmo del loop. Antes se guardaba relativo
    // al chasis y solo se actualizaba con cada frame de cámara: si el chasis giraba entre frames,
    // el PD jalaba la torreta de regreso al objetivo viejo, y en giros rápidos se perdía el tag.
    //
    // Signos: el ángulo positivo de la torreta es hacia donde apunta un tx positivo (derecha),
    // y el yaw del IMU de FTC es positivo hacia la izquierda. Si el chasis gira a la izquierda,
    // la torreta tiene que girar a la derecha respecto al chasis. TURRET_YAW_SIGN = +1 es esa
    // deducción. Si al girar el chasis la torreta se va del tag EN LA MISMA dirección del giro,
    // el signo es el otro: se invierte en vivo con dpad ARRIBA del gamepad 2.
    private double turretYawSign = 1.0;
    private boolean lastDpadUp = false;

    private double aimFieldBearingDeg = 0.0;  // hacia dónde está el objetivo, respecto al campo
    private boolean bearingFromTag = false;   // true si el bearing viene de ver el tag
    private double yawUnwrappedDeg = 0.0;     // yaw acumulado sin el salto de ±180°
    private double lastYawRawDeg = 0.0;
    private boolean yawInitialized = false;

    // Compensación directa del giro del chasis (feedforward): potencia por cada °/s de giro, para
    // que la torreta contrarreste el giro AL MISMO TIEMPO que el chasis gira, sin esperar a que
    // se acumule error. Con la escala medida, la torreta gira ~1500 °/s a potencia completa, así
    // que hacen falta ~0.0007 por °/s (antes 0.003: compensaba 4 veces de más y se pasaba).
    // Va FUERA de la rampa de potencia: con rampa llegaba tarde.
    private double gyroFfGain = 0.0007;
    private static final double GYRO_FF_STEP = 0.0001; // paso del ajuste en vivo (suma/resta)

    // ===== Apuntado en cascada (visión + encoder de la torreta) =====
    // La cámara manda frames lento y con retraso; el encoder se lee en cada vuelta del loop.
    // Por eso la visión NO maneja el motor directamente: cuando llega un frame nuevo solo fija
    // un ÁNGULO OBJETIVO, y un PD sobre el encoder persigue ese ángulo en cada vuelta.
    // Así la torreta reacciona al ritmo del loop y se frena con la velocidad real del motor,
    // en vez de ir dando tumbos cada vez que llega un frame.
    // La relación aimKp/aimKd marca a qué velocidad intenta acercarse al objetivo: con estos
    // valores pide unos 4 °/s por cada grado de error, una velocidad desde la que sí alcanza a
    // frenar sin pasarse.
    // Reescalados a grados REALES (antes cada "grado" del código eran ~4 grados reales).
    private double aimKp = 0.008;  // potencia por grado de error de ángulo
    private double aimKd = 0.002;  // frenado por cada grado/segundo que gira la torreta
    // Anticipar cómo cambia la dirección al gol al trasladarse el robot (con el objetivo respecto
    // al campo, los giros ya los cubre el IMU; esto es solo lo de desplazarse). Con 0 la torreta
    // esperaba a que apareciera el error y siempre iba un paso atrás. 0.001 anticipa ~1/3 de ese
    // movimiento; súbelo en vivo ("Aim rate FF") si sigue quedándose atrás al desplazarte.
    // La estimación tiene protecciones contra brincos de la cámara (ver abajo).
    private double aimRateFf = 0.0003;

    private double aimTargetAngleDeg = 0.0;
    private boolean aimTargetValid = false;
    private double lastTx = 0.0; // último tx recibido, para el chequeo de signos en telemetría
    // Hora (en el reloj de aimClock) a la que se tomó el último frame usado. Un frame es nuevo si
    // se tomó después. Antes se detectaba "la antigüedad bajó", pero si el loop va más lento que
    // la cámara se pueden leer dos frames seguidos con el segundo un poco más viejo al leerlo,
    // y ese frame nuevo se perdía.
    private double lastFrameCaptureMs = -1.0;
    private static final double NEW_FRAME_MIN_GAP_MS = 2.0;
    private double turretRateDegPerSec = 0.0;      // filtrada, la que usa el control
    private double rawTurretRateDegPerSec = 0.0;   // sin filtrar, solo para ver el ruido
    private static final double TURRET_RATE_FILTER = 0.20;
    private static final double MAX_VELOCITY_TERM = 0.40; // tope del término de velocidad (pot.)
    private static final double LIMIT_APPROACH_GAIN = 0.01; // pot. máx. hacia afuera por grado al límite
    private double chassisYawRateFiltered = 0.0;
    private static final double CHASSIS_RATE_FILTER = 0.5;

    // Qué tan rápido se mueve el objetivo (el ángulo al que hay que apuntar cambia mientras el
    // robot avanza, aunque el chasis no gire). Sin esto, un control por posición siempre va
    // atrás del blanco: corrige, el blanco ya se movió, vuelve a corregir. Con esto la torreta
    // acompaña el movimiento y el error que le queda por cerrar es mucho más chico.
    private double aimTargetRateDegPerSec = 0.0;
    private static final double AIM_RATE_FILTER = 0.35; // suaviza el ruido entre frames
    // Protecciones de esa estimación (antes un brinco chico dividido entre un dt de 0.02 s se
    // multiplicaba x50 y llegaba directo a la potencia):
    // - Se mide sobre una ventana de al menos 50 ms, no entre cada par de frames.
    // - Un brinco de más de 15° entre frames (reenganche, cambio de tag o de pipeline) no se toma
    //   como movimiento: se reinicia la estimación.
    // - Tope de 90 °/s: trasladándose, la dirección al gol rara vez cambia más rápido que eso.
    private static final double MAX_AIM_TARGET_RATE_DEG_PER_SEC = 90.0;
    private static final double AIM_RATE_MIN_WINDOW_S = 0.05;

    // Números de AprilTag del gol. VACÍO = acepta cualquiera (y escoge el más cercano a donde ya
    // se sabe que está el gol). Si la telemetría "Tags que ve" muestra cuál es el del gol, ponlo
    // aquí, por ejemplo {24}, para ignorar por completo los de las paredes.
    private static final int[] GOAL_TAG_IDS = {};
    private String lastSeenTagIds = "";

    // Brinco de rumbo que necesita confirmación antes de aceptarse.
    private static final double BEARING_CONFIRM_DEG = 20.0;
    private static final int BEARING_CONFIRM_FRAMES = 3;
    private double pendingJumpBearingDeg = 0.0;
    private int pendingJumpCount = 0;
    private static final double AIM_BEARING_JUMP_DEG = 15.0;
    private double aimRateRefBearingDeg = 0.0;   // rumbo al inicio de la ventana de medición
    private final ElapsedTime aimFrameTimer = new ElapsedTime(); // duración de esa ventana

    // Abajo de esta velocidad se considera que la torreta está detenida, y ahí sí se aplica la
    // potencia mínima para vencer la fricción. Yendo en movimiento no se aplica, porque taparía
    // el frenado del término derivativo.
    private static final double STATIC_RATE_DEG_PER_SEC = 5.0;

    // Historial de ángulos de la torreta, para compensar el retraso de la cámara: el tx que
    // llega ahora se midió hace "staleness" milisegundos, cuando la torreta estaba en otro
    // ángulo. Sumarlo al ángulo actual deja el objetivo corrido y hace que se pase.
    private static final int ANGLE_HISTORY_SIZE = 128;
    private final double[] angleHistoryDeg = new double[ANGLE_HISTORY_SIZE];
    private final double[] yawHistoryDeg = new double[ANGLE_HISTORY_SIZE];
    private final double[] odomHistoryDeg = new double[ANGLE_HISTORY_SIZE];
    private final double[] angleHistoryMs = new double[ANGLE_HISTORY_SIZE];
    private int angleHistoryCount = 0;
    private int angleHistoryIndex = 0;
    private final ElapsedTime aimClock = new ElapsedTime();

    // Resultados de la Limelight más viejos que esto (ms) se ignoran
    private static final long MAX_LL_STALENESS_MS = 100;

    // Diagnóstico de la Limelight (ver por qué tagVisible puede dar false), mostrado en telemetría.
    private boolean lastLLResultIsNull = true;
    private boolean lastLLValid = false;
    private double lastLLTa = 0.0;
    private double lastLLStaleness = -1;
    private int lastLLFiducialCount = 0;

    // Configuración Flywheel (Recuperación rápida)
    private final double ENCODER_CPR = 28.0;
    private final double ULTRA_RATIO = 2.89;

    private double kS = 0.08;
    private double kV = 0.000488;
    private double kP = 0.0050;
    private double kI = 0.0010;
    private double kD = 0.00002;

    // Recuperación agresiva del flywheel (para ráfagas): si las RPM caen más de ENTER (fracción
    // del objetivo), da potencia máxima hasta volver a quedar a menos de EXIT; luego retoma PID + feedforward.
    private static final double RECOVERY_ENTER_FRACTION = 0.03;
    private static final double RECOVERY_EXIT_FRACTION = 0.01;
    private static final double RECOVERY_POWER = 1.0;
    private boolean recovering = false;

    private double lastShooterPower = 0.0; // potencia aplicada al shooter (para telemetría)

    // Boost de objetivo en ráfagas: al detectar la caída de RPM de la primera bola, sube el objetivo
    // burstBoostFraction durante la ráfaga, para que las bolas siguientes salgan desde RPM más altas.
    // Se arma solo cuando el shooter ya alcanzó su objetivo (así no se activa durante el arranque).
    // Ajustable en vivo con gamepad 2 (ver sección de ajuste de PID/boost más abajo).
    private static final double BURST_ARM_FRACTION = 0.02;    // RPM a menos de esto del objetivo = listo
    private static final double SHOT_DETECT_FRACTION = 0.05;  // caída que se considera un disparo
    // Para armarse (poder detectar un disparo), el shooter debe estar estable cerca del objetivo
    // base por este tiempo. Así una bajada natural (fricción de los engranes, o el rebote al
    // terminar un boost) no se toma como disparo.
    private static final double BURST_ARM_STABLE_S = 0.3;
    // Al terminar la ráfaga, el boost baja en rampa en este tiempo en vez de caer de golpe.
    private static final double BOOST_RAMP_DOWN_S = 0.4;
    private double boostLevel = 0.0; // 0 = sin boost, 1 = boost completo
    private double shooterRpmFiltered = 0.0;
    private static final double SHOOTER_RPM_FILTER = 0.4;
    private final ElapsedTime armTimer = new ElapsedTime();
    private final ElapsedTime boostTimer = new ElapsedTime();
    private double burstBoostFraction = 0.08;                 // aumento del objetivo durante la ráfaga
    private static final double BURST_HOLD_SECONDS = 0.8;     // sin nuevas caídas por este tiempo = fin de la ráfaga
    private boolean burstArmed = false;
    private boolean burstActive = false;
    private double lastTargetRPM = 0.0;

    // --- Ajuste en vivo de kP/kI/kV/boost de ráfaga (gamepad 2) ---
    // LB/RB eligen el parámetro; Y sube, A baja (x1.1 / ÷1.1 cada pulsación).
    private static final String[] TUNABLE_NAMES = {
            "kP", "kI", "kV", "Boost ráfaga", "Aim kP", "Aim kD", "Aim pot. mín",
            "Gyro FF", "Aim rate FF", "Rampa torreta"};
    // Estos dos se ajustan sumando, no multiplicando, para poder llegar a 0 y pasar a negativo.
    private static final int TUNABLE_GYRO_FF = 7;
    private static final int TUNABLE_AIM_RATE_FF = 8;
    private static final double AIM_RATE_FF_STEP = 0.0001;
    private int tunableIndex = 0;
    private boolean lastTuneLeft = false;
    private boolean lastTuneRight = false;
    private boolean lastTuneUp = false;
    private boolean lastTuneDown = false;
    private ElapsedTime burstTimer = new ElapsedTime();


    private double integralSum = 0.0;
    private double maxIntegralPowerContribution = 0.25;
    private double lastRPM = 0.0; // derivada sobre la medición (sin "golpe" al cambiar el objetivo)
    private ElapsedTime pidTimer = new ElapsedTime();
    private ElapsedTime telemetryTimer = new ElapsedTime();

    private double targetRPM = 0.0;

    // Filtro anti-parpadeo y Escaneo Automático
    private ElapsedTime tagLostTimer = new ElapsedTime();
    private static final double TAG_MEMORY_TIMEOUT = 0.3;

    // Rotación de pipelines de la Limelight si lleva tiempo sin detectar el AprilTag.
    // Configura los pipelines 0, 1 y 2 en la interfaz web de la Limelight.
    private static final int PIPELINE_COUNT = 3;
    private static final double PIPELINE_SWITCH_SECONDS = 1.0; // tiempo en cada pipeline antes de pasar al siguiente
    // Sin tag por este tiempo, empieza a rotar pipelines. Antes era a los 0.3 s: en un movimiento
    // brusco el tag se perdía un instante, la cámara se cambiaba a un pipeline que no busca
    // AprilTags y quedaba ciega hasta 2 s aunque la torreta ya estuviera apuntando bien.
    private static final double PIPELINE_SEARCH_AFTER_S = 3.0;
    private ElapsedTime pipelineTimer = new ElapsedTime();
    private int currentPipeline = 0;
    private boolean sweepDirectionRight = true;

    private static final double INTAKE_POWER_SCALE = 0.8;

    @Override
    public void runOpMode() {

        Chassis chassis = new Chassis(hardwareMap, telemetry);
        Robot robot = new Robot(hardwareMap, telemetry);

        List<LynxModule> allHubs = hardwareMap.getAll(LynxModule.class);
        for (LynxModule module : allHubs) {
            module.setBulkCachingMode(LynxModule.BulkCachingMode.AUTO);
        }

        limelight = hardwareMap.get(Limelight3A.class, "limelight");
        imu = hardwareMap.get(IMU.class, "imu");
        batteryVoltageSensor = hardwareMap.voltageSensor.iterator().next();

        shooter = hardwareMap.get(DcMotorEx.class, "shooter");
        shooter.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        shooter.setDirection(DcMotor.Direction.REVERSE);
        shooter.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);

        turret = hardwareMap.get(DcMotorEx.class, "turret");
        turret.setDirection(DcMotor.Direction.REVERSE);
        turret.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        turret.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);

        RevHubOrientationOnRobot orientation = new RevHubOrientationOnRobot(
                RevHubOrientationOnRobot.LogoFacingDirection.BACKWARD,
                RevHubOrientationOnRobot.UsbFacingDirection.RIGHT
        );
        imu.initialize(new IMU.Parameters(orientation));
        if (RESET_YAW_ON_INIT) {
            imu.resetYaw();
        }

        double startHeading = START_HEADING_DEG;

        // Pinpoint: se busca primero como "pinpoint" y, si no, se toma el que esté configurado con
        // CUALQUIER nombre (el ejemplo de goBILDA usa "odo"). Antes solo se buscaba "pinpoint":
        // con otro nombre el código entraba sin avisar al modo IMU + cámara, y la torreta seguía
        // lo que veía la cámara en vez de la odometría.
        pinpoint = hardwareMap.tryGet(GoBildaPinpointDriver.class, "pinpoint");
        if (pinpoint == null) {
            List<GoBildaPinpointDriver> pinpoints = hardwareMap.getAll(GoBildaPinpointDriver.class);
            if (!pinpoints.isEmpty()) {
                pinpoint = pinpoints.get(0);
            }
        }
        String pinpointName = pinpoint != null ? hardwareMap.getNamesOf(pinpoint).toString() : "";
        if (pinpoint != null) {
            pinpoint.setOffsets(X_POD_OFFSET_MM, Y_POD_OFFSET_MM, DistanceUnit.MM);
            pinpoint.setEncoderResolution(POD_TYPE);
            pinpoint.setEncoderDirections(X_POD_DIRECTION, Y_POD_DIRECTION);
            pinpoint.resetPosAndIMU();
            // Con odometría la velocidad del objetivo es limpia (no viene de la cámara), así que
            // se puede anticipar completa: ~1 / velocidad máxima de la torreta.
            aimRateFf = 0.0007;
        }

        limelight.pipelineSwitch(0);
        limelight.start();

        if (pinpoint != null) {
            telemetry.addLine("ODOMETRÍA: ENCONTRADA " + pinpointName
                    + " -> la torreta apunta con odometría.");
        } else {
            telemetry.addLine("!! ODOMETRÍA: NO ENCONTRADA. Agrega el goBILDA Pinpoint en la "
                    + "configuración. Mientras, la torreta usa IMU + cámara.");
        }
        telemetry.addLine("Torreta AL FRENTE y robot en su marca antes de START.");
        telemetry.update();

        waitForStart();

        // La posición de arranque es el origen: (0, 0) mirando hacia la Hive. Se fija al dar Start
        // y no en init, por si el robot se acomodó después de inicializar.
        if (pinpoint != null) {
            pinpoint.setPosition(new Pose2D(DistanceUnit.INCH, 0, 0, AngleUnit.DEGREES, 0));
            // Se espera (máx. 0.3 s) a que el Pinpoint ya reporte el cero: si no, las primeras
            // vueltas pueden leer la posición vieja (por ejemplo, si el robot se cargó o acomodó
            // después de INIT) y la torreta saldría disparada hacia un objetivo equivocado.
            ElapsedTime settleTimer = new ElapsedTime();
            while (opModeIsActive() && settleTimer.seconds() < 0.3) {
                pinpoint.update();
                Pose2D p0 = pinpoint.getPosition();
                if (Math.abs(p0.getX(DistanceUnit.INCH)) < 0.5
                        && Math.abs(p0.getY(DistanceUnit.INCH)) < 0.5
                        && Math.abs(p0.getHeading(AngleUnit.DEGREES)) < 1.0) {
                    break;
                }
            }
        }

        // El encoder se reseteó en init: si alguien movió la torreta a mano después, esto la regresa al frente.
        turret.setTargetPosition(0);
        turret.setMode(DcMotor.RunMode.RUN_TO_POSITION);
        turret.setPower(0.15); // con la escala correcta la torreta es rápida: 0.30 era un jalón

        ElapsedTime initTimer = new ElapsedTime();
        initTimer.reset();

        while (opModeIsActive() && turret.isBusy() && initTimer.seconds() < 1.5) {
            telemetry.addLine("Centrando torreta al frente (0°)...");
            telemetry.update();
        }

        turret.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);

        boolean lastDpadRight = false;
        boolean lastDpadLeft = false;
        boolean unwinding = false;

        pidTimer.reset();
        boostTimer.reset();
        armTimer.reset();
        tagLostTimer.reset();
        pipelineTimer.reset();
        telemetryTimer.reset();
        turretSlewTimer.reset();
        turretStartTimer.reset();
        lastRPM = getRPM();
        shooterRpmFiltered = lastRPM;

        while (opModeIsActive()) {

            // =========================================================
            // 1. LECTURA DE IMU Y GIROSCOPIO (GYRO FEEDFORWARD)
            // =========================================================
            YawPitchRollAngles orientationData = imu.getRobotYawPitchRollAngles();
            double yaw = orientationData.getYaw(AngleUnit.DEGREES);
            limelight.updateRobotOrientation(yaw);

            // Yaw acumulado: el IMU brinca de +180 a -180, y ese brinco metido en el objetivo
            // respecto al campo sería un error de 360° de golpe. Se va sumando el cambio de
            // cada vuelta, normalizado, para tener un ángulo continuo.
            if (!yawInitialized) {
                lastYawRawDeg = yaw;
                yawInitialized = true;
            }
            yawUnwrappedDeg += AngleUnit.normalizeDegrees(yaw - lastYawRawDeg);
            lastYawRawDeg = yaw;

            AngularVelocity angularVelocity = imu.getRobotAngularVelocity(AngleUnit.DEGREES);
            // Filtro ligero: un golpe al chasis da un pico de giro de un solo instante que, como la
            // compensación sale sin rampa, llegaba directo al motor como un jalón. Este filtro
            // quita esos picos sin retrasar de forma notable la compensación de un giro real.
            chassisYawRateFiltered +=
                    CHASSIS_RATE_FILTER * (angularVelocity.zRotationRate - chassisYawRateFiltered);
            double chassisYawRate = chassisYawRateFiltered;

            // dpad arriba (gamepad 2): invierte el signo de la compensación del giro. Se ajusta
            // el rumbo guardado para que el objetivo no brinque en el momento del cambio.
            boolean curDpadUp = gamepad2.dpad_up;
            if (curDpadUp && !lastDpadUp) {
                aimFieldBearingDeg += 2.0 * turretYawSign * yawUnwrappedDeg;
                turretYawSign = -turretYawSign;
            }
            lastDpadUp = curDpadUp;

            // Botón del stick izquierdo (gamepad 2): prende/apaga la corrección con cámara en modo
            // odometría. Al apagarla se borra lo aprendido, para que apunte solo por geometría.
            boolean curVisionToggle = gamepad2.left_stick_button;
            if (curVisionToggle && !lastVisionToggle) {
                visionCorrectionEnabled = !visionCorrectionEnabled;
                visionOffsetDeg = 0.0;
            }
            lastVisionToggle = curVisionToggle;

            // Velocidad a la que debe girar la torreta respecto al chasis para contrarrestar el
            // giro del chasis (dato del IMU, limpio y al ritmo del loop).
            double counterRate = turretYawSign * chassisYawRate;
            double gyroFeedForward = counterRate * gyroFfGain;

            // Odometría: dónde está el robot y hacia dónde mira, y de ahí el ángulo de torreta que
            // apunta al gol. Esto cubre giros Y desplazamientos, en cada vuelta del loop.
            if (pinpoint != null) {
                pinpoint.update();
                Pose2D pose = pinpoint.getPosition();
                odomX = pose.getX(DistanceUnit.INCH);
                odomY = pose.getY(DistanceUnit.INCH);
                odomHeadingDeg = pose.getHeading(AngleUnit.DEGREES);
                double h = Math.toRadians(odomHeadingDeg);
                // Posición del eje de la torreta en la cancha.
                double px = odomX + TURRET_OFFSET_X_IN * Math.cos(h) - TURRET_OFFSET_Y_IN * Math.sin(h);
                double py = odomY + TURRET_OFFSET_X_IN * Math.sin(h) + TURRET_OFFSET_Y_IN * Math.cos(h);
                double dx = GOAL_X_IN - px;
                double dy = GOAL_Y_IN - py;
                odomGoalDistIn = Math.hypot(dx, dy);
                double goalBearingDeg = Math.toDegrees(Math.atan2(dy, dx)); // antihorario, cancha
                // Ángulo del gol respecto al frente del robot, pasado a la convención de la
                // torreta (turretYawSign = +1: ángulo positivo de torreta hacia la derecha).
                odomTargetDeg = -turretYawSign
                        * AngleUnit.normalizeDegrees(goalBearingDeg - odomHeadingDeg);

                // Velocidad a la que cambia ese ángulo por DESPLAZARSE (la parte del giro ya la
                // cubren counterRate y gyroFeedForward). Sale de la odometría, sin ruido de cámara.
                double dtOdom = odomRateTimer.seconds();
                odomRateTimer.reset();
                if (odomTargetInit && dtOdom > 0.001 && dtOdom < 0.2) {
                    double totalRate = AngleUnit.normalizeDegrees(odomTargetDeg - lastOdomTargetDeg) / dtOdom;
                    double translationRate = totalRate - counterRate;
                    aimTargetRateDegPerSec += 0.3 * (translationRate - aimTargetRateDegPerSec);
                    aimTargetRateDegPerSec = clamp(aimTargetRateDegPerSec, MAX_AIM_TARGET_RATE_DEG_PER_SEC);
                }
                lastOdomTargetDeg = odomTargetDeg;
                odomTargetInit = true;
            }

            // Auto-aim siempre activo; mover el stick derecho del gamepad 2 toma control manual mientras se mueve
            boolean manualOverride = Math.abs(gamepad2.right_stick_x) > MANUAL_OVERRIDE_DEADZONE;

            double turretPositionTicks = turret.getCurrentPosition();
            double turretAngleDeg = turretPositionTicks / TICKS_PER_DEGREE;
            // Velocidad de la torreta, filtrada. Con 7.5 ticks por grado hay poca resolución, y
            // la velocidad que calcula el hub a partir de eso brinca bastante a baja velocidad.
            // Sin filtrar, ese ruido entra multiplicado por Aim kD y se vuelve potencia al azar
            // que tapa la corrección.
            rawTurretRateDegPerSec = turret.getVelocity() / TICKS_PER_DEGREE;
            turretRateDegPerSec +=
                    TURRET_RATE_FILTER * (rawTurretRateDegPerSec - turretRateDegPerSec);
            double desiredTurretPower = 0;    // corrección (pasa por la rampa)
            double turretFeedForward = 0.0;   // compensación directa del giro (sin rampa)
            boolean aimActive = false;        // true si esta vuelta la torreta está apuntando
            boolean targetOutOfRange = false;

            // Guarda el ángulo de este instante, para poder consultar después en qué ángulo
            // estaba la torreta cuando la cámara tomó la foto que llegue más adelante.
            angleHistoryMs[angleHistoryIndex] = aimClock.milliseconds();
            angleHistoryDeg[angleHistoryIndex] = turretAngleDeg;
            yawHistoryDeg[angleHistoryIndex] = yawUnwrappedDeg;
            odomHistoryDeg[angleHistoryIndex] = odomTargetDeg;
            angleHistoryIndex = (angleHistoryIndex + 1) % ANGLE_HISTORY_SIZE;
            if (angleHistoryCount < ANGLE_HISTORY_SIZE) {
                angleHistoryCount++;
            }

            // Primera vuelta: el robot arrancó viendo el gol, así que el gol está hacia donde
            // apunta START_GOAL_TURRET_ANGLE_DEG con el yaw de este momento. Se usa ese valor fijo
            // y no el ángulo medido, por si la torreta no terminó de centrarse al arrancar.
            if (!aimTargetValid) {
                aimFieldBearingDeg = START_GOAL_TURRET_ANGLE_DEG - turretYawSign * yawUnwrappedDeg;
                bearingFromTag = false;
                aimTargetValid = true;
            }

            // Desenredado de cables (con histéresis)
            if (Math.abs(turretAngleDeg) >= UNWIND_THRESHOLD_DEG) {
                unwinding = true;
            } else if (Math.abs(turretAngleDeg) <= UNWIND_EXIT_DEG) {
                unwinding = false;
            }

            if (gamepad2.dpad_down) {
                if (Math.abs(turretAngleDeg) > CENTER_TOLERANCE_DEG) {
                    desiredTurretPower = clamp(-turretAngleDeg * CENTER_KP, CENTER_MAX_POWER);
                }
                // El rumbo al gol se conserva: al soltar, la torreta vuelve a apuntar al gol.
            }
            else if (unwinding && !manualOverride) {
                // Ignora el auto-aim y regresa la torreta hacia el centro (0°). Al terminar vuelve
                // a apuntar al gol: como el objetivo siempre se lleva al rango ±165° (o espera en
                // el límite), ya no puede volver a pasarse de 175° y desenredar en ciclo.
                desiredTurretPower = clamp(-turretAngleDeg * UNWIND_KP, UNWIND_MAX_POWER);
            }
            else if (!manualOverride) {
                LLResult result = limelight.getLatestResult();

                boolean tagVisible = result != null && result.isValid() && result.getTa() > 0.0
                        && result.getStaleness() <= MAX_LL_STALENESS_MS;

                // Diagnóstico: por qué tagVisible puede dar false aunque la Limelight sí detecte
                // (se ve en su propia página web). Se muestra siempre en telemetría, abajo.
                lastLLResultIsNull = result == null;
                if (result != null) {
                    lastLLValid = result.isValid();
                    lastLLTa = result.getTa();
                    lastLLStaleness = result.getStaleness();
                    lastLLFiducialCount = result.getFiducialResults() != null
                            ? result.getFiducialResults().size() : 0;
                } else {
                    lastLLValid = false;
                    lastLLTa = 0.0;
                    lastLLStaleness = -1;
                    lastLLFiducialCount = 0;
                }

                if (tagVisible) {
                    tagLostTimer.reset();
                    pipelineTimer.reset(); // con tag visible se queda en el pipeline actual
                    double tx = result.getTx();
                    lastTx = tx;

                    // Frame nuevo (la antigüedad del dato bajó de golpe): la visión fija el rumbo
                    // del objetivo respecto al campo. Se usan el ángulo de la torreta Y el yaw del
                    // chasis que había CUANDO se tomó la foto, porque en ese rato ya se movieron.
                    // Antigüedad REAL de la foto: lo que la cámara tardó en tomarla y procesarla,
                    // más lo que lleva en el Control Hub. Antes solo se contaba lo segundo y se
                    // quedaba 20-40 ms corto: en un giro brusco eso son ~10° de error por frame.
                    double imageAgeMs = lastLLStaleness
                            + result.getCaptureLatency() + result.getTargetingLatency();
                    double frameCaptureMs = aimClock.milliseconds() - imageAgeMs;
                    if (frameCaptureMs > lastFrameCaptureMs + NEW_FRAME_MIN_GAP_MS) {
                        lastFrameCaptureMs = frameCaptureMs;
                        int idx = historyIndexAtMsAgo(imageAgeMs);
                        boolean steadyForVision =
                                Math.abs(chassisYawRate) < VISION_LEARN_MAX_YAW_RATE
                                && Math.abs(turretRateDegPerSec) < VISION_LEARN_MAX_TURRET_RATE;
                        double angleAtCapture = idx >= 0 ? angleHistoryDeg[idx] : turretAngleDeg;
                        double yawAtCapture = idx >= 0 ? yawHistoryDeg[idx] : yawUnwrappedDeg;

                        if (pinpoint != null) {
                            // Con odometría, la cámara NO fija el rumbo: corrige el error de la odometría.
                            // Se compara lo que vio la cámara (ángulo de torreta + tx al tomar la foto) contra lo
                            // que calculaba la odometría en ese mismo instante, y esa diferencia se va aprendiendo
                            // poco a poco. Absorbe el error de GOAL_X_IN/GOAL_Y_IN y lo que la odometría se desvía.
                            double odomAtCapture = idx >= 0 ? odomHistoryDeg[idx] : odomTargetDeg;
                            double expected = odomAtCapture + visionOffsetDeg;
                            // De los tags visibles, el que cae más cerca de donde la odometría dice que está el gol.
                            double bestMeasured = Double.NaN;
                            double bestErr = Double.MAX_VALUE;
                            lastSeenTagIds = "";
                            List<LLResultTypes.FiducialResult> fids = result.getFiducialResults();
                            if (fids != null) {
                                for (LLResultTypes.FiducialResult fr : fids) {
                                    lastSeenTagIds += fr.getFiducialId() + " ";
                                    if (!isGoalTag(fr.getFiducialId())) {
                                        continue;
                                    }
                                    double m = angleAtCapture + fr.getTargetXDegrees();
                                    double e = Math.abs(AngleUnit.normalizeDegrees(m - expected));
                                    if (e < bestErr) {
                                        bestErr = e;
                                        bestMeasured = m;
                                    }
                                }
                            }
                            if (Double.isNaN(bestMeasured) && GOAL_TAG_IDS.length == 0) {
                                bestMeasured = angleAtCapture + tx;
                                bestErr = Math.abs(AngleUnit.normalizeDegrees(bestMeasured - expected));
                            }
                            // Solo se aprende si la diferencia es razonable: un tag de pared o una detección falsa
                            // quedaría lejísimos y se ignora.
                            if (visionCorrectionEnabled && !Double.isNaN(bestMeasured)
                                    && bestErr < VISION_GATE_DEG && steadyForVision) {
                                double err = AngleUnit.normalizeDegrees(bestMeasured - odomAtCapture);
                                visionOffsetDeg += VISION_OFFSET_GAIN * (err - visionOffsetDeg);
                                visionOffsetDeg = clamp(visionOffsetDeg, VISION_OFFSET_MAX_DEG);
                                bearingFromTag = true;
                            }
                        } else {
                            // La cancha tiene más AprilTags que los del gol (en las paredes). Antes se
                            // usaba el que la cámara reportara como principal, y si veía uno de pared
                            // el rumbo brincaba hacia allá y la torreta salía disparada al límite.
                            // Ahora, de los tags visibles, se toma el que queda más cerca de donde ya
                            // sabemos que está el gol (si GOAL_TAG_IDS tiene números, solo esos).
                            double candidate = Double.NaN;
                            double bestDiff = Double.MAX_VALUE;
                            lastSeenTagIds = "";
                            List<LLResultTypes.FiducialResult> fiducials = result.getFiducialResults();
                            if (fiducials != null) {
                                for (LLResultTypes.FiducialResult fr : fiducials) {
                                    lastSeenTagIds += fr.getFiducialId() + " ";
                                    if (!isGoalTag(fr.getFiducialId())) {
                                        continue;
                                    }
                                    double b = angleAtCapture + fr.getTargetXDegrees()
                                            - turretYawSign * yawAtCapture;
                                    double d = Math.abs(AngleUnit.normalizeDegrees(b - aimFieldBearingDeg));
                                    if (d < bestDiff) {
                                        bestDiff = d;
                                        candidate = b;
                                    }
                                }
                            }
                            if (Double.isNaN(candidate) && GOAL_TAG_IDS.length == 0) {
                                candidate = angleAtCapture + tx - turretYawSign * yawAtCapture;
                            }
                            // Si solo se ven tags que no son del gol, este frame no sirve.
                            boolean useFrame = !Double.isNaN(candidate);
                            if (!useFrame) {
                                candidate = aimFieldBearingDeg;
                            }

                            // Se toma el equivalente más cercano al rumbo actual (un rumbo y el mismo
                            // ±360° apuntan igual; sin esto parecería un brinco de 360°).
                            double bearingDiff = AngleUnit.normalizeDegrees(candidate - aimFieldBearingDeg);
                            double newBearing = aimFieldBearingDeg + bearingDiff;

                            // Un brinco grande de un solo frame (reflejo, detección falsa) no se acepta
                            // de inmediato: se necesitan BEARING_CONFIRM_FRAMES frames seguidos que lo
                            // confirmen. Una corrección real entra en ~0.1 s; un frame malo, nunca.
                            boolean acceptFrame = true;
                            if (Math.abs(bearingDiff) > BEARING_CONFIRM_DEG) {
                                if (pendingJumpCount > 0 && Math.abs(
                                        AngleUnit.normalizeDegrees(newBearing - pendingJumpBearingDeg)) < 5.0) {
                                    pendingJumpCount++;
                                } else {
                                    pendingJumpBearingDeg = newBearing;
                                    pendingJumpCount = 1;
                                }
                                acceptFrame = pendingJumpCount >= BEARING_CONFIRM_FRAMES;
                            }
                            // Girando rápido no se cambia el rumbo con la cámara: el IMU lo
                            // sostiene, y la cámara corrige en cuanto el robot se estabiliza.
                            if (useFrame && acceptFrame && steadyForVision) {
                                pendingJumpCount = 0;
                            } else {
                                useFrame = false; // se ignora este frame: no toca rumbo ni velocidad
                            }

                            if (useFrame) {
                                // Qué tan rápido se mueve el objetivo respecto al campo (al trasladarse el
                                // robot), medido sobre una ventana de al menos 50 ms.
                                double window = aimFrameTimer.seconds();
                                boolean jumped = !bearingFromTag
                                        || Math.abs(newBearing - aimFieldBearingDeg) > AIM_BEARING_JUMP_DEG
                                        || window > 0.5;
                                if (jumped) {
                                    // Reenganche o brinco: no es movimiento real, se reinicia la medición.
                                    aimTargetRateDegPerSec = 0.0;
                                    aimRateRefBearingDeg = newBearing;
                                    aimFrameTimer.reset();
                                } else if (window >= AIM_RATE_MIN_WINDOW_S) {
                                    double rawRate = (newBearing - aimRateRefBearingDeg) / window;
                                    aimTargetRateDegPerSec +=
                                            AIM_RATE_FILTER * (rawRate - aimTargetRateDegPerSec);
                                    aimTargetRateDegPerSec = clamp(
                                            aimTargetRateDegPerSec, MAX_AIM_TARGET_RATE_DEG_PER_SEC);
                                    aimRateRefBearingDeg = newBearing;
                                    aimFrameTimer.reset();
                                }
                                // (si la ventana aún no llega a 50 ms, se espera al siguiente frame)

                                aimFieldBearingDeg = newBearing;
                                bearingFromTag = true;
                            }
                        }
                    }
                } else {
                    // Sin tag más allá de la memoria corta: rota al siguiente pipeline
                    if (tagLostTimer.seconds() >= PIPELINE_SEARCH_AFTER_S
                            && pipelineTimer.seconds() > PIPELINE_SWITCH_SECONDS) {
                        currentPipeline = (currentPipeline + 1) % PIPELINE_COUNT;
                        limelight.pipelineSwitch(currentPipeline);
                        pipelineTimer.reset();
                    }
                    if (tagLostTimer.seconds() >= TAG_MEMORY_TIMEOUT && pinpoint == null) {
                        // Sin odometría, la estimación de movimiento venía de la cámara y ya es
                        // vieja. Con odometría sigue siendo válida (no depende de la cámara).
                        aimTargetRateDegPerSec = 0.0;
                    }
                }

                if (!tagVisible && gamepad2.b) {
                    // Búsqueda a propósito (B mantenido), para el tag de la cara de atrás del gol.
                    if (turretAngleDeg >= AUTO_AIM_LIMIT_DEG) {
                        sweepDirectionRight = false;
                    } else if (turretAngleDeg <= -AUTO_AIM_LIMIT_DEG) {
                        sweepDirectionRight = true;
                    }
                    desiredTurretPower = sweepDirectionRight ? SWEEP_POWER : -SWEEP_POWER;
                    // Si no encuentra nada, al soltar B vuelve a apuntar al último rumbo del gol.
                } else {
                    // Con o sin tag a la vista, la torreta persigue el rumbo guardado, traducido a
                    // ángulo de torreta con el yaw de ESTA vuelta. Así, aunque el tag se pierda en
                    // un giro rápido, la torreta sigue apuntando hacia donde estaba el gol y lo
                    // vuelve a encontrar en cuanto regresa a la cámara.
                    // Con odometría: ángulo calculado por geometría + la corrección de la cámara.
                    // Sin odometría: rumbo guardado traducido con el yaw del IMU.
                    double rawTarget = (pinpoint != null)
                            ? odomTargetDeg + (visionCorrectionEnabled ? visionOffsetDeg : 0.0)
                            : aimFieldBearingDeg + turretYawSign * yawUnwrappedDeg;

                    // Desenredado de verdad: un mismo rumbo se apunta igual con X que con X±360.
                    // Si el robot giró mucho, el objetivo puede dar 250°, que la torreta no
                    // alcanza por ese lado, pero es lo mismo que −110°, que sí alcanza dándose la
                    // vuelta por el otro. Antes se quedaba pegada en el tope de su lado.
                    // Como el rango del auto-aim (±165°) mide menos de 360°, cada rumbo tiene a lo
                    // más UN equivalente alcanzable. Si cae en el hueco de atrás (entre 165° y
                    // 180°), espera en el límite del lado donde ya está, sin cruzar todo: así no
                    // va y viene de un lado a otro con el objetivo justo atrás.
                    // Con ±300° de rango, un mismo rumbo puede tener DOS equivalentes alcanzables
                    // (por ejemplo +180° y −180°). Se escoge el más cercano a donde ya está la
                    // torreta: así, mientras el gol se mueve, la sigue sin brincos, y solo cuando
                    // ese equivalente se sale del rango se da la vuelta hacia el otro (eso es el
                    // desenredado: nunca acumula más de ±300°).
                    double wrapped = AngleUnit.normalizeDegrees(rawTarget);
                    double best = Double.NaN;
                    for (int k = -1; k <= 1; k++) {
                        double cand = wrapped + 360.0 * k;
                        if (Math.abs(cand) <= AUTO_AIM_LIMIT_DEG
                                && (Double.isNaN(best)
                                    || Math.abs(cand - turretAngleDeg) < Math.abs(best - turretAngleDeg))) {
                            best = cand;
                        }
                    }
                    if (!Double.isNaN(best)) {
                        aimTargetAngleDeg = best;
                    } else {
                        // Solo pasa si el rango del auto-aim fuera menor a 180°.
                        aimTargetAngleDeg = turretAngleDeg >= 0 ? AUTO_AIM_LIMIT_DEG : -AUTO_AIM_LIMIT_DEG;
                        targetOutOfRange = true;
                    }

                    desiredTurretPower = aimPower(aimTargetAngleDeg, turretAngleDeg, counterRate);
                    // La compensación directa del giro se suma después de la rampa (abajo).
                    turretFeedForward = gyroFeedForward;
                    aimActive = true;
                }
            }
            else {
                desiredTurretPower = gamepad2.right_stick_x * MANUAL_TURRET_POWER_SCALE;
                // El manual es temporal: al soltar el stick, el auto-aim vuelve a apuntar al gol.
            }

            // Rampa de potencia, SOLO sobre la corrección: limita qué tan rápido puede cambiar,
            // para que no dé el jalón seco de un proporcional. La compensación del giro del
            // chasis NO pasa por la rampa: tiene que salir al instante o la torreta llega tarde
            // a cada giro ("primero se mueve y luego corrige").
            double slewStep = turretSlewPerSec * turretSlewTimer.seconds();
            turretSlewTimer.reset();
            double powerDelta = desiredTurretPower - lastTurretPower;
            if (Math.abs(powerDelta) > slewStep) {
                desiredTurretPower = lastTurretPower + Math.signum(powerDelta) * slewStep;
            }
            lastTurretPower = desiredTurretPower;

            // Arranque suave: en el primer segundo la potencia máxima de la torreta sube de 0.3 a
            // su tope, para que no salga a fondo al dar Start.
            double maxPowerNow = Math.min(MAX_TURRET_POWER,
                    TURRET_START_POWER + (MAX_TURRET_POWER - TURRET_START_POWER)
                            * turretStartTimer.seconds() / TURRET_SOFT_START_S);
            double turretPower = clamp(desiredTurretPower + turretFeedForward, maxPowerNow);

            // Muro suave: cerca del límite del apuntado, la potencia HACIA AFUERA se va reduciendo
            // (a 20° del límite, máximo 0.6; a 10°, 0.3; en el límite, 0). Antes solo se cortaba
            // al llegar a 165°: con potencia 1.0 la torreta llegaba rápido, se seguía de largo,
            // pasaba de 175°, entraba el desenredado de golpe y podía repetirse en ciclo.
            if (aimActive) {
                double roomDeg = AUTO_AIM_LIMIT_DEG - Math.abs(turretAngleDeg);
                boolean outward = Math.signum(turretPower) == Math.signum(turretAngleDeg);
                if (outward) {
                    double maxOut = Math.max(0.0, roomDeg) * LIMIT_APPROACH_GAIN;
                    if (Math.abs(turretPower) > maxOut) {
                        turretPower = Math.signum(turretPower) * maxOut;
                    }
                }
            }

            // Límite suave del apuntado, sobre la potencia total.
            if (aimActive && ((turretAngleDeg >= AUTO_AIM_LIMIT_DEG && turretPower > 0)
                    || (turretAngleDeg <= -AUTO_AIM_LIMIT_DEG && turretPower < 0))) {
                turretPower = 0.0;
                lastTurretPower = 0.0;
                targetOutOfRange = true;
            }

            double limitedPower = applyTurretLimits(turretPositionTicks, turretPower);
            if (limitedPower == 0.0 && turretPower != 0.0) {
                // Se cortó por un límite: que la rampa arranque de 0 al salir de ahí, en vez de
                // acumular una corrección que no se está aplicando.
                lastTurretPower = 0.0;
            }

            turret.setPower(limitedPower);

            // =========================================================
            // 2. GAMEPAD 2: CONTROL DE RPM (DE 25 EN 25)
            // =========================================================
            boolean currentDpadRight = gamepad2.dpad_right;
            if (currentDpadRight && !lastDpadRight) {
                targetRPM += 25.0;
            }
            lastDpadRight = currentDpadRight;

            boolean currentDpadLeft = gamepad2.dpad_left;
            if (currentDpadLeft && !lastDpadLeft) {
                targetRPM -= 25.0;
                if (targetRPM < 0) targetRPM = 0.0;
            }
            lastDpadLeft = currentDpadLeft;

            if (gamepad2.x) {
                targetRPM = 0.0;
            }

            // Ajuste en vivo: LB/RB elige el parámetro, Y sube y A baja (x1.1 / ÷1.1 por
            // pulsación; "Gyro FF" suma y resta, para poder llegar a 0 y pasar a negativo).
            boolean curTuneLeft = gamepad2.left_bumper;
            if (curTuneLeft && !lastTuneLeft) {
                tunableIndex = (tunableIndex + TUNABLE_NAMES.length - 1) % TUNABLE_NAMES.length;
            }
            lastTuneLeft = curTuneLeft;

            boolean curTuneRight = gamepad2.right_bumper;
            if (curTuneRight && !lastTuneRight) {
                tunableIndex = (tunableIndex + 1) % TUNABLE_NAMES.length;
            }
            lastTuneRight = curTuneRight;

            boolean curTuneUp = gamepad2.y;
            boolean curTuneDown = gamepad2.a;
            if (curTuneUp && !lastTuneUp) {
                switch (tunableIndex) {
                    case 0: kP *= 1.1; break;
                    case 1: kI *= 1.1; break;
                    case 2: kV *= 1.1; break;
                    case 3: burstBoostFraction = Math.min(0.30, burstBoostFraction + 0.01); break;
                    case 4: aimKp *= 1.1; break;
                    case 5: aimKd *= 1.1; break;
                    case 6: minTurretPower *= 1.1; break;
                    case TUNABLE_GYRO_FF: gyroFfGain += GYRO_FF_STEP; break;
                    case TUNABLE_AIM_RATE_FF: aimRateFf += AIM_RATE_FF_STEP; break;
                    case 9: turretSlewPerSec *= 1.1; break;
                }
            } else if (curTuneDown && !lastTuneDown) {
                switch (tunableIndex) {
                    case 0: kP /= 1.1; break;
                    case 1: kI /= 1.1; break;
                    case 2: kV /= 1.1; break;
                    case 3: burstBoostFraction = Math.max(0.0, burstBoostFraction - 0.01); break;
                    case 4: aimKp /= 1.1; break;
                    case 5: aimKd /= 1.1; break;
                    case 6: minTurretPower /= 1.1; break;
                    case TUNABLE_GYRO_FF: gyroFfGain -= GYRO_FF_STEP; break;
                    case TUNABLE_AIM_RATE_FF: aimRateFf -= AIM_RATE_FF_STEP; break;
                    case 9: turretSlewPerSec /= 1.1; break;
                }
            }
            lastTuneUp = curTuneUp;
            lastTuneDown = curTuneDown;

            // =========================================================
            // 3. PID DEL SHOOTER (con recuperación agresiva para ráfagas)
            // =========================================================
            // RPM filtradas: la lectura del encoder del shooter trae ruido, y multiplicado por kP
            // hacía brincar la potencia entre ~0.55 y 1.0 sin disparar (se sentía como arrancar y
            // frenar). Con el filtro se mueve en un rango mucho más angosto, casi sin retraso.
            shooterRpmFiltered += SHOOTER_RPM_FILTER * (getRPM() - shooterRpmFiltered);
            double currentRPM = shooterRpmFiltered;

            // Boost del objetivo durante la ráfaga (el cambio manual de objetivo reinicia la detección)
            // Antes esto se alimentaba solo: una bajada de 3% sin disparar activaba el boost, la
            // recuperación a fondo se pasaba, al terminar el boost el objetivo caía 8% de golpe y el
            // PID cortaba la potencia, el shooter bajaba de más y eso contaba como otro disparo.
            // Resultado: arrancaba y frenaba sin parar.
            if (targetRPM != lastTargetRPM) {
                lastTargetRPM = targetRPM;
                burstArmed = false;
                burstActive = false;
                boostLevel = 0.0;
                armTimer.reset();
            }
            double dtBoost = boostTimer.seconds();
            boostTimer.reset();
            if (targetRPM <= 0) {
                burstArmed = false;
                burstActive = false;
                boostLevel = 0.0;
            } else {
                boolean nearTarget =
                        Math.abs(currentRPM - targetRPM) <= targetRPM * BURST_ARM_FRACTION;
                if (!nearTarget) {
                    armTimer.reset();
                }
                // Se arma solo tras estar estable cerca del objetivo BASE un rato.
                if (!burstActive && nearTarget && armTimer.seconds() >= BURST_ARM_STABLE_S) {
                    burstArmed = true;
                }
                // Disparo = caída de más de 5% (estando armado, o durante una ráfaga ya activa).
                boolean shotDrop = currentRPM < targetRPM * (1.0 - SHOT_DETECT_FRACTION);
                if (shotDrop && (burstArmed || burstActive)) {
                    burstActive = true;
                    burstArmed = false;
                    burstTimer.reset();
                }
                if (burstActive && burstTimer.seconds() > BURST_HOLD_SECONDS) {
                    burstActive = false;
                    armTimer.reset(); // para volver a armarse debe estabilizarse otra vez
                }
                // El boost entra completo al detectar el disparo y, al terminar la ráfaga, baja en
                // rampa: así el PID no corta la potencia de golpe.
                if (burstActive) {
                    boostLevel = 1.0;
                } else {
                    boostLevel = Math.max(0.0, boostLevel - dtBoost / BOOST_RAMP_DOWN_S);
                }
            }
            double effTarget = targetRPM * (1.0 + burstBoostFraction * boostLevel);

            double error = effTarget - currentRPM;
            double dt = pidTimer.seconds();
            pidTimer.reset();

            // Derivada sobre la medición: no da picos cuando effTarget salta por el boost
            double derivative = dt > 0 ? -(currentRPM - lastRPM) / dt : 0.0;
            lastRPM = currentRPM;

            if (targetRPM <= 0) {
                shooter.setPower(0.0);
                lastShooterPower = 0.0;
                integralSum = 0.0;
                recovering = false;
            } else {
                // Potencia máxima SOLO para recuperar la caída de un disparo real (ráfaga activa), y
                // solo hasta el objetivo BASE. El último tramo hacia el objetivo con boost lo hace el
                // PID. Antes perseguía a fondo el objetivo con boost y se pasaba.
                if (!burstActive) {
                    recovering = false;
                } else if (!recovering && currentRPM < targetRPM * (1.0 - RECOVERY_ENTER_FRACTION)) {
                    recovering = true;
                } else if (recovering && currentRPM >= targetRPM * (1.0 - RECOVERY_EXIT_FRACTION)) {
                    recovering = false;
                }

                if (!recovering && Math.abs(error) < 150.0) {
                    integralSum += error * dt;
                    double maxIntegralSum = maxIntegralPowerContribution / kI;
                    integralSum = Math.min(maxIntegralSum, Math.max(-maxIntegralSum, integralSum));
                }

                double feedForward = (kV * effTarget) + kS;
                double feedbackPID = (kP * error) + (kI * integralSum) + (kD * derivative);

                double rawVoltage = batteryVoltageSensor.getVoltage();
                double voltageMultiplier = 12.0 / Math.max(rawVoltage, 8.0);

                double calculatedPower = (feedForward + feedbackPID) * voltageMultiplier;
                calculatedPower = Math.min(1.0, Math.max(0.0, calculatedPower));

                // En recuperación: potencia máxima (el integrador queda congelado para evitar windup)
                lastShooterPower = recovering ? RECOVERY_POWER : calculatedPower;
                shooter.setPower(lastShooterPower);
            }

            // =========================================================
            // 4. GAMEPAD 1: CHASIS (más lento con "A") E INTAKE DE DOS MOTORES (AL 80%)
            // =========================================================
            // El bumper derecho se movió a "A" porque R1/L1 ahora controlan el intake.
            double driveScale = gamepad1.a ? SHOOT_SPEED_SCALE : 1.0;

            // Field-centric siempre activo. Con "Y" (gamepad 1) y el robot mirando al frente del
            // campo, se recalibra el yaw del IMU. Se movió aquí desde left_bumper, que ahora
            // suelta los dos motores del intake.
            if (gamepad1.y) {
                imu.resetYaw();
                startHeading = 0.0;
                // El yaw crudo pasa a 0 en la siguiente lectura; sin esto el yaw acumulado de la
                // torreta vería ese salto como si el chasis hubiera girado de golpe.
                lastYawRawDeg = 0.0;
            }
            double hRad = Math.toRadians(yaw + startHeading);
            double fieldFwd = -gamepad1.left_stick_y * driveScale;  // adelante del campo
            double fieldRight = gamepad1.left_stick_x * driveScale; // derecha del campo
            double robotFwd = fieldFwd * Math.cos(hRad) - fieldRight * Math.sin(hRad);
            double robotRight = fieldFwd * Math.sin(hRad) + fieldRight * Math.cos(hRad);
            chassis.move2(-robotFwd, robotRight, gamepad1.right_stick_x * driveScale);

            // Intake:
            // - R1 (right_bumper) agarra con mI1 y mI2 juntos; L1 (left_bumper) suelta los dos juntos.
            // - R2 (right_trigger) agarra SOLO con mI1; L2 (left_trigger) suelta SOLO con mI1.
            // Los gatillos (R2/L2) mandan sobre los bumpers en mI1, por si se presionan a la vez.
            double mi1Power = 0.0;
            double mi2Power = 0.0;

            if (gamepad1.right_bumper) {
                mi1Power = 1.0 * INTAKE_POWER_SCALE;
                mi2Power = 1.0 * INTAKE_POWER_SCALE;
            } else if (gamepad1.left_bumper) {
                mi1Power = -1.0 * INTAKE_POWER_SCALE;
                mi2Power = -1.0 * INTAKE_POWER_SCALE;
            }

            if (gamepad1.right_trigger > 0.2) {
                mi1Power = 1.0 * INTAKE_POWER_SCALE;
            } else if (gamepad1.left_trigger > 0.2) {
                mi1Power = -1.0 * INTAKE_POWER_SCALE;
            }

            robot.mI1.setPower(mi1Power);
            robot.mI2.setPower(mi2Power);

            // =========================================================
            // 5. TELEMETRÍA CONTROLADA (Cada 100ms)
            // =========================================================
            if (telemetryTimer.milliseconds() > 100) {
                // Listo si está en o por encima del objetivo (durante el boost va más arriba a propósito)
                boolean rpmEnRango = targetRPM > 0 && currentRPM >= targetRPM - RPM_TOLERANCE;
                String modo;
                if (gamepad2.dpad_down) modo = "CENTRANDO";
                else if (manualOverride) modo = "MANUAL";
                else if (unwinding) modo = "DESENREDANDO";
                else if (targetOutOfRange) modo = "GOL DETRÁS - espera en el límite";
                else if (pinpoint != null) modo = tagLostTimer.seconds() <= TAG_MEMORY_TIMEOUT
                        ? (visionCorrectionEnabled ? "ODOMETRÍA + cámara corrigiendo" : "ODOMETRÍA")
                        : "ODOMETRÍA (sin ver tag)";
                else if (tagLostTimer.seconds() <= TAG_MEMORY_TIMEOUT) modo = "AUTO (Locked)";
                else if (gamepad2.b) modo = "BUSCANDO (B)";
                else modo = bearingFromTag
                        ? "SIN TAG - apunta al último rumbo visto del gol (B busca)"
                        : "SIN TAG - apunta al gol por IMU, desde el inicio (B busca)";

                // ---- Lo importante, arriba (en el Driver Station caben pocas líneas) ----
                telemetry.addData("Modo Torreta", modo);
                telemetry.addData("Torreta actual / objetivo", "%.0f° / %.0f°  (máx ±%.0f°)",
                        turretAngleDeg, aimTargetAngleDeg, MAX_TURRET_ANGLE_DEG);
                // Prueba del IMU: gira el robot a la IZQUIERDA y el yaw debe SUBIR.
                // Si no cambia al girar el robot, el IMU no está midiendo el giro del chasis.
                telemetry.addData("IMU yaw / giro", "%.0f° / %.0f °/s", yaw, chassisYawRate);
                telemetry.addData("Signo compensación (dpad ARRIBA invierte)", "%+.0f", turretYawSign);
                if (pinpoint != null) {
                    // Prueba: empuja el robot hacia ADELANTE -> X sube; a la IZQUIERDA -> Y sube;
                    // giro a la IZQUIERDA -> heading sube.
                    telemetry.addData("Odometría X / Y / heading", "%.1f\" / %.1f\" / %.0f°",
                            odomX, odomY, odomHeadingDeg);
                    telemetry.addData("Al gol: distancia", "%.0f\"", odomGoalDistIn);
                    telemetry.addData("Corrección con cámara (stick izq. G2)", visionCorrectionEnabled
                            ? String.format("PRENDIDA (%+.1f°)", visionOffsetDeg) : "APAGADA");
                } else {
                    telemetry.addLine("Odometría: NO encontrada (sin 'pinpoint' en la config)");
                }
                telemetry.addData("Shooter Target / Actual", "%.0f / %.0f RPM", targetRPM, currentRPM);
                telemetry.addData("Shooter listo", recovering ? "RECUPERANDO..." : (rpmEnRango ? "SÍ (RPM OK)" : "ESPERANDO..."));
                telemetry.addData("Ajuste en vivo (LB/RB elige, Y sube, A baja)",
                        "%s = %.6f", TUNABLE_NAMES[tunableIndex], getTunableValue(tunableIndex));

                // ---- Diagnóstico (más abajo) ----
                telemetry.addData("Objetivo efectivo", "%.0f RPM%s", effTarget, burstActive ? " (BOOST ráfaga)" : "");
                telemetry.addData("Giro chasis -> torreta debe ir", "%.0f °/s", counterRate);
                telemetry.addData("Vel. torreta cruda / filtrada", "%.0f / %.0f °/s",
                        rawTurretRateDegPerSec, turretRateDegPerSec);
                telemetry.addData("Término de velocidad (x Aim kD)", "%.3f pot.",
                        (counterRate - turretRateDegPerSec) * aimKd);
                telemetry.addData("Vel. objetivo", "%.0f °/s", aimTargetRateDegPerSec);
                // CHEQUEO DE SIGNOS: con el robot quieto y el tag a la vista, mueve la torreta a
                // mano (stick derecho del gamepad 2). Este número debe QUEDARSE QUIETO.
                telemetry.addData("Chequeo ángulo+tx (debe ser fijo)", "%.1f°",
                        turretAngleDeg + lastTx);
                telemetry.addData("Tags que ve (IDs)", lastSeenTagIds.isEmpty() ? "-" : lastSeenTagIds);
                telemetry.addData("Pipeline Limelight", currentPipeline);
                telemetry.addData("LL diagnóstico", "null=%b válido=%b ta=%.3f staleness=%.0fms tags=%d",
                        lastLLResultIsNull, lastLLValid, lastLLTa, lastLLStaleness, lastLLFiducialCount);
                telemetry.addData("Shooter potencia / ticks/s / posición", "%.2f / %.0f / %d",
                        lastShooterPower, shooter.getVelocity(), shooter.getCurrentPosition());
                telemetry.update();
                telemetryTimer.reset();
            }
        }

        chassis.stopChassis();
        robot.mI1.setPower(0.0);
        robot.mI2.setPower(0.0);
        shooter.setPower(0.0);
        turret.setPower(0.0);
        limelight.stop();
    }

    /**
     * Potencia para llevar la torreta al ángulo objetivo: PD sobre el encoder.
     * El término derivativo usa la velocidad real medida por el encoder (no la derivada de tx),
     * así frena al ritmo del loop y no al de la cámara.
     */
    /**
     * Corrección del error de apuntado (sin la compensación directa del giro del chasis, que se
     * suma aparte, después de la rampa, para que no llegue tarde).
     */
    private double aimPower(double targetAngleDeg, double currentAngleDeg, double counterRate) {
        double angleError = targetAngleDeg - currentAngleDeg;
        // La zona muerta solo apaga el término proporcional: el de velocidad sigue activo para
        // que, aun "centrada", la torreta acompañe el giro del chasis sin esperar a acumular error.
        boolean inDeadzone = Math.abs(angleError) <= DEADZONE_TX;
        double proportional = inDeadzone ? 0.0 : angleError * aimKp;

        // Frenado sobre la velocidad RELATIVA a la que debería ir para contrarrestar el giro del
        // chasis (dato del IMU, limpio). Con el chasis quieto es el mismo frenado de antes; con el
        // chasis girando, la torreta no es frenada por compensarlo, solo por desviarse de eso.
        // El término de velocidad del objetivo (aimRateFf) va aparte y arranca en 0.
        // Tope al término de velocidad: si alguien empuja la torreta o el robot recibe un golpe,
        // la velocidad medida brinca y ese brinco, multiplicado por Aim kD, metía un golpe de
        // potencia completo. Con el tope sigue frenando, pero no puede dar un jalón violento.
        double velocityTerm = clamp((counterRate - turretRateDegPerSec) * aimKd, MAX_VELOCITY_TERM);
        double power = proportional
                + velocityTerm
                + (aimTargetRateDegPerSec * aimRateFf);
        power = clamp(power, MAX_TURRET_POWER);

        // La potencia mínima solo cuando la torreta está prácticamente detenida: es para romper
        // la fricción de arranque. Si se aplicara también en movimiento taparía el frenado del
        // término derivativo y volvería a pasarse del objetivo.
        if (!inDeadzone && Math.abs(power) < minTurretPower
                && Math.abs(turretRateDegPerSec) < STATIC_RATE_DEG_PER_SEC) {
            power = (angleError > 0) ? minTurretPower : -minTurretPower;
        }
        return power;
    }

    /** true si el tag es del gol (o si GOAL_TAG_IDS está vacío y se aceptan todos). */
    private static boolean isGoalTag(int id) {
        if (GOAL_TAG_IDS.length == 0) {
            return true;
        }
        for (int goalId : GOAL_TAG_IDS) {
            if (goalId == id) {
                return true;
            }
        }
        return false;
    }

    /** Posición en el historial más cercana a hace msAgo milisegundos, o -1 si está vacío. */
    private int historyIndexAtMsAgo(double msAgo) {
        if (angleHistoryCount == 0) {
            return -1;
        }
        double targetMs = aimClock.milliseconds() - Math.max(0.0, msAgo);
        int best = -1;
        double bestDiff = Double.MAX_VALUE;
        for (int i = 0; i < angleHistoryCount; i++) {
            double diff = Math.abs(angleHistoryMs[i] - targetMs);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = i;
            }
        }
        return best;
    }

    private double getTunableValue(int index) {
        switch (index) {
            case 0: return kP;
            case 1: return kI;
            case 2: return kV;
            case 3: return burstBoostFraction;
            case 4: return aimKp;
            case 5: return aimKd;
            case 6: return minTurretPower;
            case TUNABLE_GYRO_FF: return gyroFfGain;
            case TUNABLE_AIM_RATE_FF: return aimRateFf;
            case 9: return turretSlewPerSec;
            default: return 0.0;
        }
    }

    private static double clamp(double value, double maxAbs) {
        return Math.max(-maxAbs, Math.min(maxAbs, value));
    }

    private double applyTurretLimits(double currentTicks, double requestedPower) {
        if (currentTicks >= MAX_TURRET_TICKS && requestedPower > 0) {
            return 0.0;
        }
        if (currentTicks <= MIN_TURRET_TICKS && requestedPower < 0) {
            return 0.0;
        }
        return requestedPower;
    }

    private double getRPM() {
        // Valor absoluto: si el encoder cuenta al revés que la potencia (cables del motor invertidos),
        // la velocidad sale negativa y el PID creería que el shooter está parado y le daría todo.
        double ticksPerSec = Math.abs(shooter.getVelocity());
        return (ticksPerSec / ENCODER_CPR) * 60.0 / ULTRA_RATIO;
    }
}
