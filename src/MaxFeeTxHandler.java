import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;


//I acknowledge that I am aware of the academic integrity guidelines of this
//        course, and that I worked on this assignment independently without any
//        unauthorized help with coding or testing. - Mohand Sayed


public class MaxFeeTxHandler {

    private UTXOPool utxoPool;

    /** Creates a handler whose UTXOPool is a defensive copy of {@code utxoPool}. */
    public MaxFeeTxHandler(UTXOPool utxoPool) {
        this.utxoPool = new UTXOPool(utxoPool);
    }

    /**
     * Returns a mutually valid set of at most {@code maxTxs} transactions from {@code possibleTxs}
     * with the maximum total fee, and updates the UTXO pool. The fee of a transaction is the sum of
     * its input values minus the sum of its output values.
     */
    public Transaction[] handleTxs(Transaction[] possibleTxs, int maxTxs) {
        int n = possibleTxs.length;
        boolean[] ok = new boolean[n];
        double[] fee = new double[n];
        int[] dep = new int[n];
        int[] conf = new int[n];
        ArrayList<HashSet<UTXO>> claimed = new ArrayList<>();
        HashMap<ByteArrayWrapper, Integer> index = new HashMap<>();

        for (int i = 0; i < n; i++)
            index.put(new ByteArrayWrapper(possibleTxs[i].getHash()), i);

        for (int i = 0; i < n; i++) {
            Transaction tx = possibleTxs[i];
            HashSet<UTXO> seen = new HashSet<>();
            boolean valid = true;
            double inSum = 0, outSum = 0;

            for (int k = 0; k < tx.numInputs(); k++) {
                Transaction.Input in = tx.getInput(k);
                UTXO u = new UTXO(in.prevTxHash, in.outputIndex);
                if (!seen.add(u))
                    valid = false;
                Transaction.Output out = utxoPool.getTxOutput(u);
                if (out == null) {
                    Integer p = index.get(new ByteArrayWrapper(in.prevTxHash));
                    if (p == null || p == i || in.outputIndex < 0) {
                        valid = false;
                        continue;
                    }
                    out = possibleTxs[p].getOutput(in.outputIndex);
                    if (out == null) {
                        valid = false;
                        continue;
                    }
                    dep[i] |= 1 << p;
                }
                if (!Crypto.verifySignature(out.address, tx.getRawDataToSign(k), in.signature))
                    valid = false;
                inSum += out.value;
            }

            for (Transaction.Output out : tx.getOutputs()) {
                if (out.value < 0)
                    valid = false;
                outSum += out.value;
            }

            fee[i] = inSum - outSum;
            ok[i] = valid && fee[i] >= 0;
            claimed.add(seen);
        }

        for (int i = 0; i < n; i++)
            for (int j = i + 1; j < n; j++)
                for (UTXO u : claimed.get(i))
                    if (claimed.get(j).contains(u)) {
                        conf[i] |= 1 << j;
                        conf[j] |= 1 << i;
                        break;
                    }

        int bestMask = 0;
        double bestFee = 0;
        for (int mask = 1; mask < (1 << n); mask++) {
            if (Integer.bitCount(mask) > maxTxs)
                continue;
            double total = 0;
            boolean valid = true;
            for (int i = 0; i < n && valid; i++) {
                if ((mask & (1 << i)) == 0)
                    continue;
                if (!ok[i] || (dep[i] & ~mask) != 0 || (conf[i] & mask) != 0)
                    valid = false;
                else
                    total += fee[i];
            }
            if (valid && total > bestFee) {
                bestFee = total;
                bestMask = mask;
            }
        }

        ArrayList<Transaction> chosen = new ArrayList<>();
        for (int i = 0; i < n; i++)
            if ((bestMask & (1 << i)) != 0)
                chosen.add(possibleTxs[i]);

        TxHandler handler = new TxHandler(utxoPool);
        Transaction[] result = handler.handleTxs(chosen.toArray(new Transaction[0]));
        utxoPool = handler.getUTXOPool();
        return result;

    }

}
