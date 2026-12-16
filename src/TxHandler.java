import java.util.ArrayList;
import java.util.HashSet;


//I acknowledge that I am aware of the academic integrity guidelines of this
//        course, and that I worked on this assignment independently without any
//        unauthorized help with coding or testing. - Mohand Sayed


public class TxHandler {

    private UTXOPool utxoPool;

    /**
     * Creates a public ledger whose current UTXOPool (collection of unspent transaction outputs) is
     * {@code utxoPool}. 
     */
    public TxHandler(UTXOPool utxoPool) {
        this.utxoPool = new UTXOPool(utxoPool);
    }

    /**
     * @return true if:
     * (1) all outputs claimed by {@code tx} are in the current UTXO pool, 
     * (2) the signatures on each input of {@code tx} are valid, 
     * (3) no UTXO is claimed multiple times by {@code tx},
     * (4) all of {@code tx}s output values are non-negative, and
     * (5) the sum of {@code tx}s input values is greater than or equal to the sum of its output
     *     values; and false otherwise.
     */
    public boolean isValidTx(Transaction tx) {
        HashSet<UTXO> claimedUTXOs = new HashSet<>();
        double inputSum = 0;

        for (int i = 0; i < tx.numInputs(); i++) {
            Transaction.Input input = tx.getInput(i);
            UTXO utxo = new UTXO(input.prevTxHash, input.outputIndex);

            if (!utxoPool.contains(utxo))
                return false;

            Transaction.Output correspondingOutput = utxoPool.getTxOutput(utxo);

            if (!Crypto.verifySignature(correspondingOutput.address,
                    tx.getRawDataToSign(i), input.signature))
                return false;

            if (!claimedUTXOs.add(utxo))
                return false;

            inputSum += correspondingOutput.value;
        }

        double outputSum = 0;
        for (int i = 0; i < tx.numOutputs(); i++) {
            Transaction.Output output = tx.getOutput(i);

            // (4) all output values are non-negative
            if (output.value < 0)
                return false;

            outputSum += output.value;
        }

        return inputSum >= outputSum;
    }

    /**
     * Handles each epoch by receiving an unordered array of proposed transactions, checking each
     * transaction for correctness, returning a mutually valid array of accepted transactions, and
     * updating the current UTXO pool as appropriate.
     */
    public Transaction[] handleTxs(Transaction[] possibleTxs) {
        ArrayList<Transaction> accepted = new ArrayList<>();

        boolean changed = true;
        while (changed) {
            changed = false;
            for (Transaction tx : possibleTxs) {
                if (accepted.contains(tx))
                    continue;

                if (isValidTx(tx)) {
                    accepted.add(tx);
                    changed = true;

                    for (Transaction.Input input : tx.getInputs()) {
                        UTXO utxo = new UTXO(input.prevTxHash, input.outputIndex);
                        utxoPool.removeUTXO(utxo);
                    }

                    for (int i = 0; i < tx.numOutputs(); i++) {
                        UTXO utxo = new UTXO(tx.getHash(), i);
                        utxoPool.addUTXO(utxo, tx.getOutput(i));
                    }
                }
            }
        }

        return accepted.toArray(new Transaction[0]);
    }

    public UTXOPool getUTXOPool() {
        return utxoPool;
    }
}
