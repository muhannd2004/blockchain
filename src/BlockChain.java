// The BlockChain class should maintain only limited block nodes to satisfy the functionality.
// You should not have all the blocks added to the block chain in memory 
// as it would cause a memory overflow.

//I acknowledge that I am aware of the academic integrity guidelines of this
//        course, and that I worked on this assignment independently without any
//        unauthorized help with coding or testing. - Mohand Sayed


//A coinbase has no inputs, so its hash depends only on the value and the miner’s address.
// If the same miner mines two blocks, both coinbases get the same hash, so the second overwrites the first in the UTXO pool and those coins are lost.
// Bitcoin avoids this with BIP34, which puts the block height inside the coinbase, making every coinbase unique.
import java.util.ArrayList;
import java.util.HashMap;

public class BlockChain {
    public static final int CUT_OFF_AGE = 10;

    private static class Node {
        Block block;
        Node parent;
        int height;
        UTXOPool pool;

        Node(Block block, Node parent, UTXOPool pool) {
            this.block = block;
            this.parent = parent;
            this.pool = pool;
            this.height = parent == null ? 1 : parent.height + 1;
        }
    }

    private HashMap<ByteArrayWrapper, Node> nodes = new HashMap<>();
    private Node maxNode;
    private TransactionPool txPool = new TransactionPool();

    /**
     * create an empty blockchain with just a genesis block. Assume {@code genesisBlock} is a valid
     * block
     */
    public BlockChain(Block genesisBlock) {
        UTXOPool pool = new UTXOPool();
        addCoinbase(genesisBlock, pool);
        maxNode = new Node(genesisBlock, null, pool);
        nodes.put(wrap(genesisBlock.getHash()), maxNode);
    }

    /** Get the maximum height block */
    public Block getMaxHeightBlock() {
        return maxNode.block;
    }

    /** Get the UTXOPool for mining a new block on top of max height block */
    public UTXOPool getMaxHeightUTXOPool() {
        return new UTXOPool(maxNode.pool);
    }

    /** Get the transaction pool to mine a new block */
    public TransactionPool getTransactionPool() {
        return txPool;
    }

    /**
     * Add {@code block} to the blockchain if it is valid. For validity, all transactions should be
     * valid and block should be at {@code height > (maxHeight - CUT_OFF_AGE)}, where maxHeight is 
     * the current height of the blockchain.
	 * <p>
	 * Assume the Genesis block is at height 1.
     * For example, you can try creating a new block over the genesis block (i.e. create a block at 
	 * height 2) if the current blockchain height is less than or equal to CUT_OFF_AGE + 1. As soon as
	 * the current blockchain height exceeds CUT_OFF_AGE + 1, you cannot create a new block at height 2.
     * 
     * @return true if block is successfully added
     */
    public boolean addBlock(Block block) {
        if (block == null || block.getPrevBlockHash() == null)
            return false;
        Node parent = nodes.get(wrap(block.getPrevBlockHash()));
        if (parent == null || parent.height + 1 <= maxNode.height - CUT_OFF_AGE)
            return false;

        TxHandler handler = new TxHandler(parent.pool);
        Transaction[] txs = block.getTransactions().toArray(new Transaction[0]);
        if (handler.handleTxs(txs).length != txs.length)
            return false;

        UTXOPool pool = handler.getUTXOPool();
        addCoinbase(block, pool);
        Node node = new Node(block, parent, pool);
        nodes.put(wrap(block.getHash()), node);

        for (Transaction tx : txs)
            txPool.removeTransaction(tx.getHash());

        if (node.height > maxNode.height) {
            reorganize(maxNode, node);
            maxNode = node;
            prune();
        }
        return true;

    }

    /** Add a transaction to the transaction pool */
    public void addTransaction(Transaction tx) {
        txPool.addTransaction(tx);
    }

    private void reorganize(Node oldTip, Node newTip) {
        ArrayList<Transaction> removed = new ArrayList<>();
        ArrayList<Transaction> added = new ArrayList<>();
        Node a = oldTip, b = newTip;
        while (a != b) {
            if (a != null && (b == null || a.height >= b.height)) {
                removed.addAll(a.block.getTransactions());
                a = a.parent;
            } else {
                added.addAll(b.block.getTransactions());
                b = b.parent;
            }
        }
        for (Transaction tx : removed)
            txPool.addTransaction(tx);
        for (Transaction tx : added)
            txPool.removeTransaction(tx.getHash());
    }

    private void prune() {
        int min = maxNode.height - CUT_OFF_AGE;
        nodes.values().removeIf(n -> n.height < min);
        for (Node n : nodes.values())
            if (n.parent != null && n.parent.height < min)
                n.parent = null;
    }

    private void addCoinbase(Block block, UTXOPool pool) {
        Transaction coinbase = block.getCoinbase();
        pool.addUTXO(new UTXO(coinbase.getHash(), 0), coinbase.getOutput(0));
    }

    private static ByteArrayWrapper wrap(byte[] b) {
        return new ByteArrayWrapper(b);
    }

}