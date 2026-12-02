package com.example;

import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.util.List;
import java.util.Optional;
import java.util.Random;
import javafx.stage.FileChooser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.ArrayList;

public class PegSolitaire extends Application {
    static final int AUTOMATED_MOVE_DELAY_MILLIS = 600;

    private final PegSolitaireGame.GameState gameState = new PegSolitaireGame.GameState();
    private GridPane boardContainer;
    private ComboBox<PegSolitaireGame.BoardType> boardSelector;
    private ComboBox<PegSolitaireGame.GameMode> gameModeSelector;
    private final PauseTransition autoMovePause =
        new PauseTransition(Duration.millis(AUTOMATED_MOVE_DELAY_MILLIS));


    // Game Metrics (AC 3.2)
    private Label scoreLabel;
    private Label timerLabel;
    private Timeline gameTimer;
    private Button startButton;
    private Button randomizeButton;
    private Button restartButton;
    private CheckBox recordGameCheckBox;
    private Button saveRecordingButton;
    private Button openRecordingButton;
    private Timeline replayTimeline;

    @Override
    public void start(Stage primaryStage) {
        BorderPane root = new BorderPane();

        gameModeSelector = new ComboBox<>();
        gameModeSelector.getItems().setAll(PegSolitaireGame.GameMode.values());
        gameModeSelector.setValue(PegSolitaireGame.GameMode.MANUAL);
        gameModeSelector.setOnAction(e -> handleGameModeChange());



        boardSelector = new ComboBox<>();
        boardSelector.getItems().setAll(PegSolitaireGame.BoardType.values());
        boardSelector.setValue(PegSolitaireGame.BoardType.ENGLISH_33);

        boardSelector.setOnAction(e -> handleBoardSelectionChange());

        startButton = new Button("Start");
        startButton.setOnAction(e -> startGameTimer());

        randomizeButton = new Button("Randomize");
        randomizeButton.setDisable(true);
        randomizeButton.setOnAction(e -> handleRandomizeRequest());

        restartButton = new Button("Restart");
        restartButton.setOnAction(e -> handleRestartRequest());

        recordGameCheckBox = new CheckBox("Record Game");
        recordGameCheckBox.setOnAction( e ->
            gameState.setRecordingEnabled(recordGameCheckBox.isSelected())
        );

        saveRecordingButton = new Button("Save Recording");
        saveRecordingButton.setOnAction(e -> saveRecording(primaryStage));

        openRecordingButton = new Button("Open Recording");
        openRecordingButton.setOnAction(e -> openRecording(primaryStage));

        scoreLabel = new Label("Score: 0");
        timerLabel = new Label("Time: 00:00");

        String metricStyle = "-fx-font-weight: bold; -fx-font-size: 13px;";
        scoreLabel.setStyle(metricStyle);
        timerLabel.setStyle(metricStyle);

        FlowPane topBar = new FlowPane(12, 10,
            new Label("Board Size and Type:"), 
            boardSelector, 
            new Label("Mode:"),
            gameModeSelector,
            startButton,
            randomizeButton,
            restartButton,
            recordGameCheckBox,
            saveRecordingButton,
            openRecordingButton,
            scoreLabel,
            timerLabel
        );
        topBar.setAlignment(Pos.CENTER);
        topBar.setStyle("-fx-padding: 15px; -fx-background-color: #e4baba;");
        root.setTop(topBar);

        boardContainer = new GridPane();
        boardContainer.setAlignment(Pos.CENTER);
        boardContainer.setHgap(8);
        boardContainer.setVgap(8);
        boardContainer.setStyle("-fx-padding: 20px;");
        root.setCenter(boardContainer);

        setupTimer();

        initiateNewGame();

        Scene scene = new Scene(root, 950, 600);
        primaryStage.setTitle("Peg Solitaire");
        primaryStage.setScene(scene);
        primaryStage.show();

    }

    private void saveRecording(Stage owner) {
    List<PegSolitaireGame.Move> moves = gameState.getMoveHistory();
    int[][] startingGrid = gameState.getRecordingStartingGrid();
    List<PegSolitaireGame.RecordingStep> steps = gameState.getRecordingSteps();

    if (moves.isEmpty() || startingGrid == null) {
        return;
    }

    FileChooser chooser = new FileChooser();
    chooser.setTitle("Save Game Recording");
    chooser.getExtensionFilters().add(
        new FileChooser.ExtensionFilter("Text Files", "*.txt")
    );
    chooser.setInitialFileName("peg-solitaire-game.txt");

    java.io.File file = chooser.showSaveDialog(owner);
    if (file == null) {
        return;
    }

    StringBuilder recording = new StringBuilder();
    recording.append("Peg Solitaire Recording\n");
    recording.append("Board: ").append(gameState.getBoardType()).append('\n');
    recording.append("StartGrid:\n");
    appendGrid(recording, startingGrid);
    recording.append("Moves:\n");

    int moveNumber = 1;
    for (PegSolitaireGame.RecordingStep step : steps) {
        if (step.move() != null) {
            PegSolitaireGame.Move move = step.move();
            recording.append(moveNumber++)
                .append(". From (")
                .append(move.fromRow() + 1)
                .append(", ")
                .append(move.fromCol() + 1)
                .append(") to (")
                .append(move.toRow() + 1)
                .append(", ")
                .append(move.toCol() + 1)
                .append(")\n");
        } else {
            recording.append("Randomize Board:\n");
            appendGrid(recording, step.randomizedGrid());
            recording.append("End Randomize\n");
        }
    }

    try {
        Files.writeString(file.toPath(), recording.toString(), StandardCharsets.UTF_8);
    } catch (java.io.IOException exception) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Could Not Save Recording");
        alert.setContentText(exception.getMessage());
        alert.show();
    }
}

    private void appendGrid(StringBuilder target, int[][] grid) {
        for (int[] row : grid) {
            for (int col = 0; col < row.length; col++) {
                if (col > 0) {
                    target.append(',');
                }
                target.append(row[col]);
            }
            target.append('\n');
        }
    }

    private int[][] parseStartingGrid(
        List<String> lines,
        PegSolitaireGame.BoardType boardType
    ) {
        int start = lines.indexOf("StartGrid:");
        if (start == -1) {
            return boardType.createInitialGrid();
        }

        int end = -1;
        for (int i = start + 1; i < lines.size(); i++) {
            if (lines.get(i).equals("Moves:")) {
                end = i;
                break;
            }
        }
        if (end == -1) {
            throw new IllegalArgumentException("The starting grid section is incomplete.");
        }
        return parseGridRows(lines.subList(start + 1, end), boardType);
    }

    private List<PegSolitaireGame.RecordingStep> parseRecordingSteps(
        List<String> lines,
        PegSolitaireGame.BoardType boardType
    ) {
        List<PegSolitaireGame.RecordingStep> steps = new ArrayList<>();
        Pattern movePattern = Pattern.compile(
            "\\d+\\. From \\((\\d+), (\\d+)\\) to \\((\\d+), (\\d+)\\)"
        );

        int movesStart = lines.indexOf("Moves:");
        if (movesStart == -1) {
            throw new IllegalArgumentException("The file is missing its Moves section.");
        }

        for (int lineIndex = movesStart + 1; lineIndex < lines.size(); lineIndex++) {
            String line = lines.get(lineIndex).trim();
            if (line.equals("Randomize Board:")) {
                int end = lineIndex + 1;
                while (end < lines.size() && !lines.get(end).trim().equals("End Randomize")) {
                    end++;
                }
                if (end == lines.size()) {
                    throw new IllegalArgumentException(
                        "A randomized board section is missing End Randomize."
                    );
                }
                int[][] randomizedGrid =
                    parseGridRows(lines.subList(lineIndex + 1, end), boardType);
                steps.add(new PegSolitaireGame.RecordingStep(null, randomizedGrid));
                lineIndex = end;
                continue;
            }

            Matcher matcher = movePattern.matcher(line);
            if (matcher.matches()) {
                PegSolitaireGame.Move move = new PegSolitaireGame.Move(
                    Integer.parseInt(matcher.group(1)) - 1,
                    Integer.parseInt(matcher.group(2)) - 1,
                    Integer.parseInt(matcher.group(3)) - 1,
                    Integer.parseInt(matcher.group(4)) - 1
                );
                steps.add(new PegSolitaireGame.RecordingStep(move, null));
            }
        }

        return steps;
    }

    private int[][] parseGridRows(
        List<String> rows,
        PegSolitaireGame.BoardType boardType
    ) {
        int[][] shape = boardType.createInitialGrid();
        if (rows.size() != shape.length) {
            throw new IllegalArgumentException("The recorded grid has the wrong number of rows.");
        }

        int[][] grid = new int[shape.length][];
        for (int row = 0; row < shape.length; row++) {
            String[] cells = rows.get(row).trim().split(",", -1);
            if (cells.length != shape[row].length) {
                throw new IllegalArgumentException(
                    "The recorded grid has the wrong number of columns."
                );
            }

            grid[row] = new int[cells.length];
            for (int col = 0; col < cells.length; col++) {
                try {
                    grid[row][col] = Integer.parseInt(cells[col].trim());
                } catch (NumberFormatException exception) {
                    throw new IllegalArgumentException(
                        "The recorded grid contains a non-numeric cell value.",
                        exception
                    );
                }
                if (grid[row][col] < 0 || grid[row][col] > 2 ||
                    (shape[row][col] == 0) != (grid[row][col] == 0)) {
                    throw new IllegalArgumentException(
                        "The recorded grid does not match the selected board shape."
                    );
                }
            }
        }
        return grid;
    }

    private Optional<PegSolitaireGame.BoardType> parseBoardType(List<String> lines) {
    for (String line : lines) {
        if (line.startsWith("Board: ")) {
            String name = line.substring("Board: ".length()).trim();

            for (PegSolitaireGame.BoardType type : PegSolitaireGame.BoardType.values()) {
                if (type.getDisplayName().equals(name)) {
                    return Optional.of(type);
                }
            }
        }
    }

    return Optional.empty();
}

    private void openRecording(Stage owner) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open Game Recording");
        chooser.getExtensionFilters().add(
            new FileChooser.ExtensionFilter("Text Files", "*.txt")
        );

        java.io.File file = chooser.showOpenDialog(owner);
        if (file == null) {
            return;
        }

        try {
            List<String> lines =
                Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
            Optional<PegSolitaireGame.BoardType> boardType = parseBoardType(lines);
            if (boardType.isEmpty()) {
                showRecordingError("The file does not contain a recognized board type.");
                return;
            }

            int[][] startingGrid = parseStartingGrid(lines, boardType.get());
            List<PegSolitaireGame.RecordingStep> steps =
                parseRecordingSteps(lines, boardType.get());
            boolean hasMove = steps.stream().anyMatch(step -> step.move() != null);
            if (!hasMove) {
                showRecordingError("No moves were found in that file.");
                return;
            }

            replayRecording(boardType.get(), startingGrid, steps);
        } catch (java.io.IOException exception) {
            showRecordingError("Could not read the file: " + exception.getMessage());
        } catch (IllegalArgumentException exception) {
            showRecordingError("Invalid recording file: " + exception.getMessage());
        }
    }

    private void replayRecording(
        PegSolitaireGame.BoardType boardType,
        int[][] startingGrid,
        List<PegSolitaireGame.RecordingStep> steps
    ) {
        autoMovePause.stop();
        if (gameTimer != null) {
            gameTimer.stop();
        }
        if (replayTimeline != null) {
            replayTimeline.stop();
        }

        // Change the selected board without triggering its normal restart prompt.
        boardSelector.setOnAction(null);
        boardSelector.setValue(boardType);
        boardSelector.setOnAction(e -> handleBoardSelectionChange());

        gameModeSelector.setValue(PegSolitaireGame.GameMode.MANUAL);
        if (!gameState.startNewGame(boardType, startingGrid)) {
            showRecordingError("The recorded starting grid does not match the board.");
            return;
        }
        gameState.setRecordingEnabled(false);
        recordGameCheckBox.setSelected(false);
        gameState.start();

        selectedRow = -1;
        selectedCol = -1;
        scoreLabel.setText("Score: " + gameState.getScore());
        timerLabel.setText("Time: 00:00");
        renderBoard();

        setReplayControlsDisabled(true);

        int[] nextStep = {0};
        replayTimeline = new Timeline(new KeyFrame(Duration.millis(600), event -> {
            PegSolitaireGame.RecordingStep step = steps.get(nextStep[0]);
            if (step.move() == null) {
                if (!gameState.loadGridSnapshot(step.randomizedGrid())) {
                    finishReplay();
                    showRecordingError("A randomized board does not match the selected board.");
                    return;
                }
            } else {
                PegSolitaireGame.Move move = step.move();
                if (!gameState.applyMove(
                    move.fromRow(), move.fromCol(), move.toRow(), move.toCol()
                )) {
                    finishReplay();
                    showRecordingError("Move " + (nextStep[0] + 1) +
                        " is not legal for this board.");
                    return;
                }
            }

            nextStep[0]++;
            scoreLabel.setText("Score: " + gameState.getScore());
            renderBoard();

            if (nextStep[0] == steps.size()) {
                finishReplay();
            }
        }));

        replayTimeline.setCycleCount(Timeline.INDEFINITE);
        replayTimeline.playFromStart();
    }

    private void setReplayControlsDisabled(boolean disabled) {
        boardContainer.setDisable(disabled);
        boardSelector.setDisable(disabled);
        gameModeSelector.setDisable(disabled);
        startButton.setDisable(disabled);
        randomizeButton.setDisable(disabled);
        restartButton.setDisable(disabled);
        recordGameCheckBox.setDisable(disabled);
        saveRecordingButton.setDisable(disabled);
        openRecordingButton.setDisable(disabled);
    }

    private void finishReplay() {
        if (replayTimeline != null) {
            replayTimeline.stop();
        }
        gameState.finish();
        setReplayControlsDisabled(false);
        startButton.setDisable(true);
        updateRandomizeButtonState();
    }

    private void showRecordingError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Could Not Open Recording");
        alert.setContentText(message);
        alert.show();
    }

    private void handleGameModeChange() {
        gameState.setGameMode(gameModeSelector.getValue());
        if (gameState.isAutomatedMoveAllowed()) {
            scheduleAutomatedMove();
        } else {
            autoMovePause.stop();
            selectedRow = -1;
            selectedCol = -1;
            renderBoard();
        }
        updateRandomizeButtonState();
    }

    private void scheduleAutomatedMove() {
        autoMovePause.stop();

        if (!gameState.isAutomatedMoveAllowed()) {
            return;
        }

        autoMovePause.setOnFinished(event -> {
            PegSolitaireGame.AutomatedTurn turn = gameState.performAutomatedTurn();
            if (turn.moved()) {
                selectedRow = -1;
                selectedCol = -1;
                scoreLabel.setText("Score: " + gameState.getScore());
                renderBoard();
            }

            if (turn.gameOver().isPresent()) {
                handleGameOver(turn.gameOver().get());
            } else if (gameState.isAutomatedMoveAllowed()) {
                scheduleAutomatedMove();
            }
        });

        autoMovePause.playFromStart();
    }

    private void handleRandomizeRequest() {
        if (!gameState.isInProgress() || !gameState.isStarted() ||
            gameModeSelector.getValue() != PegSolitaireGame.GameMode.MANUAL) {
            return;
        }

        if (!gameState.randomizeBoard(new Random())) {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.initOwner(boardContainer.getScene().getWindow());
            alert.setTitle("Cannot Randomize Board");
            alert.setContentText("The board cannot be randomized into a playable position.");
            alert.show();
            return;
        }

        selectedRow = -1;
        selectedCol = -1;
        renderBoard();
    }

    private void updateRandomizeButtonState() {
        if (randomizeButton != null) {
            randomizeButton.setDisable(
                !gameState.isInProgress() || !gameState.isStarted() ||
                gameModeSelector.getValue() != PegSolitaireGame.GameMode.MANUAL
            );
        }
    }


    private void handleBoardSelectionChange() {
        if (gameState.isInProgress()) {
            if (confirmRestart("Change Board Type", "Are you sure you want to change the board?")) {
                initiateNewGame();
            } else {
                // Revert dropdown back to currently loaded board
                boardSelector.setValue(getCurrentBoardType());
            }
        } else {
            initiateNewGame();
        }
    }

    private void handleRestartRequest() {
        if (gameState.isInProgress()) {
            if (confirmRestart("Restart Game", "Are you sure you want to restart?")) {
                gameState.startNewGame(boardSelector.getValue());
                selectedRow = -1;
                selectedCol = -1;
                resetMetrics();
                renderBoard();
            }
        } else {
            initiateNewGame();
        }
    }

    private boolean confirmRestart(String title, String header) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText("Your current progress, score, and timer will be reset.");

        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ButtonType.OK;
    }

    /**
     * AC 3.1 & 3.2: Resets metrics, loads fresh board array, and renders UI.
     */
    private void initiateNewGame() {
        PegSolitaireGame.BoardType selectedType = boardSelector.getValue();
        if (selectedType == null) return;

        selectedRow = -1;
        selectedCol = -1;

        // AC 3.1: Reset matrix to starting positions
        gameState.startNewGame(selectedType);

        // AC 3.2: Reset metrics
        resetMetrics();

        // Render starting board
        renderBoard();

        updateRandomizeButtonState();
        scheduleAutomatedMove();
    }

    /**
     * AC 3.2: Sets timer and score to 0.
     */
    private void resetMetrics() {
        scoreLabel.setText("Score: " + gameState.getScore());
        timerLabel.setText(String.format("Time: %02d:%02d",
            gameState.getSecondsElapsed() / 60, gameState.getSecondsElapsed() % 60));

        if (gameTimer != null) {
            gameTimer.stop();
        }
        if (startButton != null) {
            startButton.setDisable(false);
        }
        updateRandomizeButtonState();
    }

    private void startGameTimer() {
        if (!gameState.start()) {
            return;
        }

        gameTimer.playFromStart();
        startButton.setDisable(true);
        updateRandomizeButtonState();
        scheduleAutomatedMove();
    }

    private void setupTimer() {
        gameTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            gameState.incrementSecondsElapsed();
            int mins = gameState.getSecondsElapsed() / 60;
            int secs = gameState.getSecondsElapsed() % 60;
            timerLabel.setText(String.format("Time: %02d:%02d", mins, secs));
        }));
        gameTimer.setCycleCount(Timeline.INDEFINITE);
    }

    private PegSolitaireGame.BoardType getCurrentBoardType() {
        return gameState.getBoardType();
    }

    private void renderBoard() {
        boardContainer.getChildren().clear();

        int[][] currentGrid = gameState.getGridSnapshot();
        int rows = currentGrid.length;
        int cols = currentGrid[0].length;

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int cellState = currentGrid[r][c];

                if (cellState == 0) {
                    continue;
                }

                StackPane cellNode = createCellNode(r, c, cellState);
                boardContainer.add(cellNode, c, r);
            }
        }
    }
        private int selectedRow = -1;
        private int selectedCol = -1;

    private StackPane createCellNode(int row, int col, int cellState) {
        StackPane cell = new StackPane();

        Circle hole = new Circle(18);
        hole.setFill(Color.rgb(60, 40, 20));
        hole.setStroke(Color.BLACK);
        cell.getChildren().add(hole);

        if (cellState == 1) {
            Circle peg = new Circle(13);

            if (row == selectedRow && col == selectedCol){
                peg.setFill(Color.GOLD);
                peg.setStroke(Color.ORANGE);
            } else {
            peg.setFill(Color.CRIMSON);
            peg.setStroke(Color.MAROON);
            }

            cell.getChildren().add(peg);
        }
        cell.setOnMouseClicked(e -> handleCellClick(row, col));
        return cell;
    }

    private void handleCellClick(int row, int col) {
        if (!gameState.isStarted() || !gameState.isInProgress()) {
            return;
        }

        int cellState = gameState.getCellState(row, col);

        if (gameModeSelector.getValue() == PegSolitaireGame.GameMode.AUTOMATED) {
            return;
        }

        if (cellState == 1) {
            if (selectedRow == row && selectedCol == col){
                selectedRow = -1;
                selectedCol = -1;
            } else {
                selectedRow = row;
                selectedCol = col;
            }
            renderBoard();
            return;
        }

        if (cellState == 2 && selectedRow != -1 && selectedCol != -1){
            if (gameState.isValidMove(selectedRow, selectedCol, row, col)) {
                executeMove(selectedRow, selectedCol, row, col);
            } else{
                System.out.println("Invalid move");
            }
        }
    }

    private void executeMove(int fromR, int fromC, int toR, int toC) {
        if (!gameState.applyMove(fromR, fromC, toR, toC)) {
            return;
        }

        // Clear Selection State
        selectedRow = -1;
        selectedCol = -1;

        scoreLabel.setText("Score: " + gameState.getScore());

        // Re-render Board UI
        renderBoard();

        checkGameOver();
    }

    private void checkGameOver() {
        if (!gameState.isInProgress()) {
            return;
        }

        Optional<PegSolitaireGame.GameOverResult> result = gameState.getGameOverResult();
        if (result.isEmpty()) {
            return;
        }

        gameState.finish();
        handleGameOver(result.get());
    }

    private void handleGameOver(PegSolitaireGame.GameOverResult gameOver) {
        autoMovePause.stop();
        if (gameTimer != null) {
            gameTimer.stop();
        }
        updateRandomizeButtonState();

        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.initOwner(boardContainer.getScene().getWindow());
            ButtonType restartBtn = new ButtonType(
                gameOver.actions().get(0),
                ButtonBar.ButtonData.OK_DONE
            );
            ButtonType exitBtn = new ButtonType(
                gameOver.actions().get(1),
                ButtonBar.ButtonData.CANCEL_CLOSE
            );
            ButtonType saveBtn = new ButtonType(
                "Save Recording",
                ButtonBar.ButtonData.OTHER
            );
            alert.getButtonTypes().setAll(restartBtn, saveBtn, exitBtn);
            alert.setTitle(gameOver.title());
            alert.setContentText(gameOver.message());

            alert.showAndWait().ifPresent(response -> {
                if (response == saveBtn) {
                    saveRecordingButton.fire();
                }
                if (response == restartBtn) {
                    initiateNewGame();
                } else if (response == exitBtn) {
                    Platform.exit();
                }
            });
        });
    }

public static void main(String[] args) {
        launch(args);
    }
}