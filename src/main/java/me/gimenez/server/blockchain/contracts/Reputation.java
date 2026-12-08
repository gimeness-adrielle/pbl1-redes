package me.gimenez.server.blockchain.contracts;

import io.reactivex.Flowable;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import javax.annotation.processing.Generated;
import org.web3j.abi.EventEncoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Event;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.Utf8String;
import org.web3j.abi.datatypes.generated.Bytes32;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.abi.datatypes.generated.Uint64;
import org.web3j.abi.datatypes.generated.Uint8;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameter;
import org.web3j.protocol.core.RemoteCall;
import org.web3j.protocol.core.RemoteFunctionCall;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.BaseEventResponse;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.tuples.generated.Tuple6;
import org.web3j.tx.Contract;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.ContractGasProvider;

/**
 * <p>Auto generated code.
 * <p><strong>Do not modify!</strong>
 * <p>Please use the <a href="https://docs.web3j.io/command_line.html">web3j command line tools</a>,
 * or the org.web3j.codegen.SolidityFunctionWrapperGenerator in the 
 * <a href="https://github.com/LFDT-web3j/web3j/tree/main/codegen">codegen module</a> to update.
 *
 * <p>Generated with web3j version 5.0.3.
 */
@SuppressWarnings("rawtypes")
@Generated("org.web3j.codegen.SolidityFunctionWrapperGenerator")
public class Reputation extends Contract {
    public static final String BINARY = "60a060405234801561001057600080fd5b5033608052608051610b8b6100376000396000818161017e01526106510152610b8b6000f3fe608060405234801561001057600080fd5b50600436106100885760003560e01c8063c66bec4f1161005b578063c66bec4f1461012e578063d0eb9c911461014e578063d5f3948814610179578063ffe7dfcc146101a057600080fd5b806342f6487a1461008d57806383bc6e9f146100bd5780638d5a10d2146100f4578063c668561714610109575b600080fd5b6000546100a0906001600160a01b031681565b6040516001600160a01b0390911681526020015b60405180910390f35b6100e66100cb3660046107c0565b6001600160a01b031660009081526001602052604090205490565b6040519081526020016100b4565b6101076101023660046107f3565b6101b3565b005b61011c6101173660046108b8565b610500565b6040516100b4969594939291906108e2565b6100e661013c3660046107c0565b60036020526000908152604090205481565b6100e661015c36600461096d565b600260209081526000928352604080842090915290825290205481565b6100a07f000000000000000000000000000000000000000000000000000000000000000081565b6101076101ae3660046107c0565b610646565b6000546001600160a01b031633146102245760405162461bcd60e51b815260206004820152602960248201527f4170656e6173206f20636f6e747261746f205061796d656e7420706f6465207260448201526832b3b4b9ba3930b91760b91b60648201526084015b60405180910390fd5b6000866003811115610238576102386109a0565b036102c85760018460ff1610158015610255575060058460ff1611155b6102925760405162461bcd60e51b815260206004820152600e60248201526d2737ba309034b73b30b634b2309760911b604482015260640161021b565b6001600160a01b0387166000908152600360205260408120805460ff871692906102bd9084906109b6565b909155506103859050565b60038660038111156102dc576102dc6109a0565b036103855760018460ff16101580156102f9575060048460ff1611155b61033a5760405162461bcd60e51b815260206004820152601260248201527143617465676f72696120696e76616c69646160701b604482015260640161021b565b6101188111156103855760405162461bcd60e51b815260206004820152601660248201527544657363726963616f206c6f6e67612064656d61697360501b604482015260640161021b565b6001600160a01b038716600090815260016020818152604083208054808401825590845292206004909202909101805490918891839160ff19909116908360038111156103d4576103d46109a0565b02179055508054610100600160b01b0319166101006001600160a01b0388160260ff60a81b191617600160a81b60ff8716021781556001810184905560028101805467ffffffffffffffff19164267ffffffffffffffff161790556003810161043e838583610a7e565b506001600160a01b038816600090815260026020526040812060019189600381111561046c5761046c6109a0565b60ff1660ff168152602001908152602001600020600082825461048f91906109b6565b90915550506001600160a01b0386168760038111156104b0576104b06109a0565b6040805187815260ff891660208201526001600160a01b038c16917f6e40f701095e848a932e0d83cc93fc8a29db52254d38d2cde601597f31399889910160405180910390a45050505050505050565b600080600080600060606000600160008a6001600160a01b03166001600160a01b03168152602001908152602001600020888154811061054257610542610b3f565b60009182526020909120600490910201805490915060ff16600381111561056b5761056b6109a0565b81546001830154600284015460038501805461010085046001600160a01b031694600160a81b900460ff16939267ffffffffffffffff16919081906105af906109f3565b80601f01602080910402602001604051908101604052809291908181526020018280546105db906109f3565b80156106285780601f106105fd57610100808354040283529160200191610628565b820191906000526020600020905b81548152906001019060200180831161060b57829003601f168201915b50505050509050965096509650965096509650509295509295509295565b336001600160a01b037f000000000000000000000000000000000000000000000000000000000000000016146106cd5760405162461bcd60e51b815260206004820152602660248201527f4170656e6173207175656d20696d706c616e746f7520706f646520636f6e666960448201526533bab930b91760d11b606482015260840161021b565b6000546001600160a01b03161561071d5760405162461bcd60e51b815260206004820152601460248201527325309032b9ba309031b7b73334b3bab930b2379760611b604482015260640161021b565b6001600160a01b0381166107825760405162461bcd60e51b815260206004820152602660248201527f456e64657265636f20696e76616c69646f20646f20636f6e747261746f2050616044820152653cb6b2b73a1760d11b606482015260840161021b565b600080546001600160a01b0319166001600160a01b0392909216919091179055565b80356001600160a01b03811681146107bb57600080fd5b919050565b6000602082840312156107d257600080fd5b6107db826107a4565b9392505050565b803560ff811681146107bb57600080fd5b600080600080600080600060c0888a03121561080e57600080fd5b610817886107a4565b965060208801356004811061082b57600080fd5b9550610839604089016107a4565b9450610847606089016107e2565b93506080880135925060a088013567ffffffffffffffff8082111561086b57600080fd5b818a0191508a601f83011261087f57600080fd5b81358181111561088e57600080fd5b8b60208285010111156108a057600080fd5b60208301945080935050505092959891949750929550565b600080604083850312156108cb57600080fd5b6108d4836107a4565b946020939093013593505050565b60ff871681526000602060018060a01b038816602084015260ff8716604084015285606084015267ffffffffffffffff8516608084015260c060a084015283518060c085015260005b818110156109475785810183015185820160e00152820161092b565b50600060e0828601015260e0601f19601f83011685010192505050979650505050505050565b6000806040838503121561098057600080fd5b610989836107a4565b9150610997602084016107e2565b90509250929050565b634e487b7160e01b600052602160045260246000fd5b808201808211156109d757634e487b7160e01b600052601160045260246000fd5b92915050565b634e487b7160e01b600052604160045260246000fd5b600181811c90821680610a0757607f821691505b602082108103610a2757634e487b7160e01b600052602260045260246000fd5b50919050565b601f821115610a79576000816000526020600020601f850160051c81016020861015610a565750805b601f850160051c820191505b81811015610a7557828155600101610a62565b5050505b505050565b67ffffffffffffffff831115610a9657610a966109dd565b610aaa83610aa483546109f3565b83610a2d565b6000601f841160018114610ade5760008515610ac65750838201355b600019600387901b1c1916600186901b178355610b38565b600083815260209020601f19861690835b82811015610b0f5786850135825560209485019460019092019101610aef565b5086821015610b2c5760001960f88860031b161c19848701351681555b505060018560011b0183555b5050505050565b634e487b7160e01b600052603260045260246000fdfea264697066735822122097f6b4abf9cbcbea0843798d3cc4947938c674d11274233bf5fdf5d9f39cc52d64736f6c63430008180033";

    private static String librariesLinkedBinary;

    public static final String FUNC_CONFIGPAYMENT = "configPayment";

    public static final String FUNC_COUNTER = "counter";

    public static final String FUNC_DEPLOYER = "deployer";

    public static final String FUNC_PAYMENT = "payment";

    public static final String FUNC_RECORD = "record";

    public static final String FUNC_REGISTER = "register";

    public static final String FUNC_SUMGRADES = "sumGrades";

    public static final String FUNC_TOTALRECORDS = "totalRecords";

    public static final Event REGISTERED_EVENT = new Event("Registered", 
            Arrays.<TypeReference<?>>asList(new TypeReference<Address>(true) {}, new TypeReference<Uint8>(true) {}, new TypeReference<Address>(true) {}, new TypeReference<Bytes32>() {}, new TypeReference<Uint8>() {}));
    ;

    @Deprecated
    protected Reputation(String contractAddress, Web3j web3j, Credentials credentials,
            BigInteger gasPrice, BigInteger gasLimit) {
        super(BINARY, contractAddress, web3j, credentials, gasPrice, gasLimit);
    }

    protected Reputation(String contractAddress, Web3j web3j, Credentials credentials,
            ContractGasProvider contractGasProvider) {
        super(BINARY, contractAddress, web3j, credentials, contractGasProvider);
    }

    @Deprecated
    protected Reputation(String contractAddress, Web3j web3j, TransactionManager transactionManager,
            BigInteger gasPrice, BigInteger gasLimit) {
        super(BINARY, contractAddress, web3j, transactionManager, gasPrice, gasLimit);
    }

    protected Reputation(String contractAddress, Web3j web3j, TransactionManager transactionManager,
            ContractGasProvider contractGasProvider) {
        super(BINARY, contractAddress, web3j, transactionManager, contractGasProvider);
    }

    public static List<RegisteredEventResponse> getRegisteredEvents(
            TransactionReceipt transactionReceipt) {
        List<Contract.EventValuesWithLog> valueList = staticExtractEventParametersWithLog(REGISTERED_EVENT, transactionReceipt);
        ArrayList<RegisteredEventResponse> responses = new ArrayList<RegisteredEventResponse>(valueList.size());
        for (Contract.EventValuesWithLog eventValues : valueList) {
            RegisteredEventResponse typedResponse = new RegisteredEventResponse();
            typedResponse.log = eventValues.getLog();
            typedResponse.user = (String) eventValues.getIndexedValues().get(0).getValue();
            typedResponse.incidentType = (BigInteger) eventValues.getIndexedValues().get(1).getValue();
            typedResponse.author = (String) eventValues.getIndexedValues().get(2).getValue();
            typedResponse.reservationId = (byte[]) eventValues.getNonIndexedValues().get(0).getValue();
            typedResponse.code = (BigInteger) eventValues.getNonIndexedValues().get(1).getValue();
            responses.add(typedResponse);
        }
        return responses;
    }

    public static RegisteredEventResponse getRegisteredEventFromLog(Log log) {
        Contract.EventValuesWithLog eventValues = staticExtractEventParametersWithLog(REGISTERED_EVENT, log);
        RegisteredEventResponse typedResponse = new RegisteredEventResponse();
        typedResponse.log = log;
        typedResponse.user = (String) eventValues.getIndexedValues().get(0).getValue();
        typedResponse.incidentType = (BigInteger) eventValues.getIndexedValues().get(1).getValue();
        typedResponse.author = (String) eventValues.getIndexedValues().get(2).getValue();
        typedResponse.reservationId = (byte[]) eventValues.getNonIndexedValues().get(0).getValue();
        typedResponse.code = (BigInteger) eventValues.getNonIndexedValues().get(1).getValue();
        return typedResponse;
    }

    public Flowable<RegisteredEventResponse> registeredEventFlowable(EthFilter filter) {
        return web3j.ethLogFlowable(filter).map(log -> getRegisteredEventFromLog(log));
    }

    public Flowable<RegisteredEventResponse> registeredEventFlowable(
            DefaultBlockParameter startBlock, DefaultBlockParameter endBlock) {
        EthFilter filter = new EthFilter(startBlock, endBlock, getContractAddress());
        filter.addSingleTopic(EventEncoder.encode(REGISTERED_EVENT));
        return registeredEventFlowable(filter);
    }

    public RemoteFunctionCall<TransactionReceipt> configPayment(String _payment) {
        final Function function = new Function(
                FUNC_CONFIGPAYMENT, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.Address(160, _payment)), 
                Collections.<TypeReference<?>>emptyList());
        return executeRemoteCallTransaction(function);
    }

    public RemoteFunctionCall<BigInteger> counter(String param0, BigInteger param1) {
        final Function function = new Function(FUNC_COUNTER, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.Address(160, param0), 
                new org.web3j.abi.datatypes.generated.Uint8(param1)), 
                Arrays.<TypeReference<?>>asList(new TypeReference<Uint256>() {}));
        return executeRemoteCallSingleValueReturn(function, BigInteger.class);
    }

    public RemoteFunctionCall<String> deployer() {
        final Function function = new Function(FUNC_DEPLOYER, 
                Arrays.<Type>asList(), 
                Arrays.<TypeReference<?>>asList(new TypeReference<Address>() {}));
        return executeRemoteCallSingleValueReturn(function, String.class);
    }

    public RemoteFunctionCall<String> payment() {
        final Function function = new Function(FUNC_PAYMENT, 
                Arrays.<Type>asList(), 
                Arrays.<TypeReference<?>>asList(new TypeReference<Address>() {}));
        return executeRemoteCallSingleValueReturn(function, String.class);
    }

    public RemoteFunctionCall<Tuple6<BigInteger, String, BigInteger, byte[], BigInteger, String>> record(
            String user, BigInteger recordIdx) {
        final Function function = new Function(FUNC_RECORD, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.Address(160, user), 
                new org.web3j.abi.datatypes.generated.Uint256(recordIdx)), 
                Arrays.<TypeReference<?>>asList(new TypeReference<Uint8>() {}, new TypeReference<Address>() {}, new TypeReference<Uint8>() {}, new TypeReference<Bytes32>() {}, new TypeReference<Uint64>() {}, new TypeReference<Utf8String>() {}));
        return new RemoteFunctionCall<Tuple6<BigInteger, String, BigInteger, byte[], BigInteger, String>>(function,
                new Callable<Tuple6<BigInteger, String, BigInteger, byte[], BigInteger, String>>() {
                    @Override
                    public Tuple6<BigInteger, String, BigInteger, byte[], BigInteger, String> call()
                            throws Exception {
                        List<Type> results = executeCallMultipleValueReturn(function);
                        return new Tuple6<BigInteger, String, BigInteger, byte[], BigInteger, String>(
                                (BigInteger) results.get(0).getValue(), 
                                (String) results.get(1).getValue(), 
                                (BigInteger) results.get(2).getValue(), 
                                (byte[]) results.get(3).getValue(), 
                                (BigInteger) results.get(4).getValue(), 
                                (String) results.get(5).getValue());
                    }
                });
    }

    public RemoteFunctionCall<TransactionReceipt> register(String user, BigInteger incidentType,
            String author, BigInteger code, byte[] reservationId, String description) {
        final Function function = new Function(
                FUNC_REGISTER, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.Address(160, user), 
                new org.web3j.abi.datatypes.generated.Uint8(incidentType), 
                new org.web3j.abi.datatypes.Address(160, author), 
                new org.web3j.abi.datatypes.generated.Uint8(code), 
                new org.web3j.abi.datatypes.generated.Bytes32(reservationId), 
                new org.web3j.abi.datatypes.Utf8String(description)), 
                Collections.<TypeReference<?>>emptyList());
        return executeRemoteCallTransaction(function);
    }

    public RemoteFunctionCall<BigInteger> sumGrades(String param0) {
        final Function function = new Function(FUNC_SUMGRADES, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.Address(160, param0)), 
                Arrays.<TypeReference<?>>asList(new TypeReference<Uint256>() {}));
        return executeRemoteCallSingleValueReturn(function, BigInteger.class);
    }

    public RemoteFunctionCall<BigInteger> totalRecords(String user) {
        final Function function = new Function(FUNC_TOTALRECORDS, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.Address(160, user)), 
                Arrays.<TypeReference<?>>asList(new TypeReference<Uint256>() {}));
        return executeRemoteCallSingleValueReturn(function, BigInteger.class);
    }

    @Deprecated
    public static Reputation load(String contractAddress, Web3j web3j, Credentials credentials,
            BigInteger gasPrice, BigInteger gasLimit) {
        return new Reputation(contractAddress, web3j, credentials, gasPrice, gasLimit);
    }

    @Deprecated
    public static Reputation load(String contractAddress, Web3j web3j,
            TransactionManager transactionManager, BigInteger gasPrice, BigInteger gasLimit) {
        return new Reputation(contractAddress, web3j, transactionManager, gasPrice, gasLimit);
    }

    public static Reputation load(String contractAddress, Web3j web3j, Credentials credentials,
            ContractGasProvider contractGasProvider) {
        return new Reputation(contractAddress, web3j, credentials, contractGasProvider);
    }

    public static Reputation load(String contractAddress, Web3j web3j,
            TransactionManager transactionManager, ContractGasProvider contractGasProvider) {
        return new Reputation(contractAddress, web3j, transactionManager, contractGasProvider);
    }

    public static RemoteCall<Reputation> deploy(Web3j web3j, Credentials credentials,
            ContractGasProvider contractGasProvider) {
        return deployRemoteCall(Reputation.class, web3j, credentials, contractGasProvider, getDeploymentBinary(), "");
    }

    public static RemoteCall<Reputation> deploy(Web3j web3j, TransactionManager transactionManager,
            ContractGasProvider contractGasProvider) {
        return deployRemoteCall(Reputation.class, web3j, transactionManager, contractGasProvider, getDeploymentBinary(), "");
    }

    @Deprecated
    public static RemoteCall<Reputation> deploy(Web3j web3j, Credentials credentials,
            BigInteger gasPrice, BigInteger gasLimit) {
        return deployRemoteCall(Reputation.class, web3j, credentials, gasPrice, gasLimit, getDeploymentBinary(), "");
    }

    @Deprecated
    public static RemoteCall<Reputation> deploy(Web3j web3j, TransactionManager transactionManager,
            BigInteger gasPrice, BigInteger gasLimit) {
        return deployRemoteCall(Reputation.class, web3j, transactionManager, gasPrice, gasLimit, getDeploymentBinary(), "");
    }

    public static void linkLibraries(List<Contract.LinkReference> references) {
        librariesLinkedBinary = linkBinaryWithReferences(BINARY, references);
    }

    private static String getDeploymentBinary() {
        if (librariesLinkedBinary != null) {
            return librariesLinkedBinary;
        } else {
            return BINARY;
        }
    }

    public static class RegisteredEventResponse extends BaseEventResponse {
        public String user;

        public BigInteger incidentType;

        public String author;

        public byte[] reservationId;

        public BigInteger code;
    }
}
