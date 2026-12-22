import java.io.IOException;

public class HelpRequest {

	public int[] diceFrequencies;
	public int[] statement;

	public double trueProb;

	public long helperId;

	HelpRequest(){

		this.diceFrequencies = new int[6];
		this.statement = new int[2];
		trueProb = 0.0;

		this.helperId = 0L;
	}

	void setHelperId(long helperId){this.helperId = helperId;}

	void parseStringIntoRolls(String inputString) throws NumberFormatException, InvalidRollException{

		int l = inputString.length();

		for (int k = 0; k < l; k++){

			char currChar = inputString.charAt(k);
			int newRoll = Integer.parseInt( String.valueOf(currChar) );

			if ( (newRoll < 1) || (newRoll > 6)){throw new InvalidRollException("An invalid number was inputted!");}

			diceFrequencies[newRoll - 1] += 1;
		}

	}

	void parseStringIntoStatement(String inputString) throws IOException, NumberFormatException, InvalidRollException{

		int l = inputString.length();

		if (l < 2){throw new IOException();}

		String amountString = inputString.substring(0, l - 1);
		int amountInt = Integer.parseInt(amountString);

		statement[0] = amountInt;

		String valuesString = inputString.substring(l-1, l);
		int valueInt = Integer.parseInt(valuesString);

		if ( (valueInt < 1) || (valueInt > 6) ){throw new InvalidRollException();}

		statement[1] = valueInt;

	}

	long[] computeTrueProbOneJolly(int totDice){

		//the statement is of the form: I reckon that there are at least
		//statementAmount of statementValues

		int statementAmount = statement[0];
		int statementValue = statement[1];

		int myDiceAmount = 0;

		for (int k = 0; k < 6; k++){myDiceAmount += diceFrequencies[k];}

		//we sum how many 1's and how many statementValues we got
		int yourValues = diceFrequencies[0] + diceFrequencies[statementValue - 1];

		//the amount of dice thrown by our opponents
		int randomDiceAmount = totDice - myDiceAmount;

		//the amount of our own dice that help our opponent need to be subtracted
		//from the amount of random throws needed to prove our opponent right
		int guessAmount = statementAmount - yourValues;

		if (randomDiceAmount < guessAmount){long[] ret = {0, 0}; return ret;}

		int k = 0;
		double errorTol = -6;
		int leftMode = (int) Math.ceil( (randomDiceAmount + 1) * ( (double) 1/3 ) - 1 );

		//the value of the sum with k = 0; i.e: probability of having exactly zero dice
		//that work towards the veracity of the statement;		

		double log10TmpSum = randomDiceAmount * Math.log10( (double) 2 / 3);

		//the probability of it being false
		double falseProb = 0.0;
		double exactProb = 0.0;

		while ( (k < guessAmount) && (k <= leftMode) ){

			if ( log10TmpSum + Math.log10(k + 1.0) >= errorTol ){

				//we add the sum term
				falseProb += Math.pow(10, log10TmpSum);
				
			}

			//via this multiplication we both update the nCk and multiply by p / (1-p)
			log10TmpSum += Math.log10(( (double) (randomDiceAmount - k) / (k + 1) ) * 0.5);

			k += 1;
		}

		while ( (k < guessAmount) && (k <= randomDiceAmount) ){

			if ( log10TmpSum + Math.log10(randomDiceAmount - k + 1.0) >= errorTol ){

				//we add the sum term
				falseProb += Math.pow(10, log10TmpSum);
				
			}

			//via this multiplication we both update the nCk and multiply by p / (1-p)
			log10TmpSum += Math.log10(( (double) (randomDiceAmount - k) / (k + 1) ) * 0.5);

			k += 1;
		}


		exactProb = Math.pow(10, log10TmpSum);
		trueProb = 1.0 - falseProb;

		exactProb = Math.round(exactProb * 100); 
		trueProb = Math.round(trueProb * 100);

		long[] ret = {(long) trueProb, (long) exactProb};

		return ret;
	}

	long[] computeTrueProbNoJolly(int totDice){

		//the statement is of the form: I reckon that there are at least
		//statementAmount of statementValues

		int statementAmount = statement[0];
		int statementValue = statement[1];

		int myDiceAmount = 0;

		for (int k = 0; k < 6; k++){myDiceAmount += diceFrequencies[k];}

		//how many statementValues we got
		int yourValues = diceFrequencies[statementValue - 1];

		//the amount of dice thrown by our opponents
		int randomDiceAmount = totDice - myDiceAmount;

		//the amount of our own dice that help our opponent need to be subtracted
		//from the amount of random throws needed to prove our opponent right
		int guessAmount = statementAmount - yourValues;

		if (randomDiceAmount < guessAmount){long[] ret = {0, 0}; return ret;}

		int k = 0;
		double errorTol = -6;
		int leftMode = (int) Math.ceil( (randomDiceAmount + 1) * ( (double) 1/6 ) - 1 );

		//the value of the sum with k = 0; i.e: probability of having exactly zero dice
		//that work towards the veracity of the statement;		

		double log10TmpSum = randomDiceAmount * Math.log10( (double) 5 / 6);

		//the probability of it being false
		double falseProb = 0.0;
		double exactProb = 0.0;

		while ( (k < guessAmount) && (k <= leftMode) ){

			if ( log10TmpSum + Math.log10(k + 1.0) >= errorTol ){

				//we add the sum term
				falseProb += Math.pow(10, log10TmpSum);
				
			}

			//via this multiplication we both update the nCk and multiply by p / (1-p)
			log10TmpSum += Math.log10(( (double) (randomDiceAmount - k) / (k + 1) ) * 0.2);

			k += 1;
		}

		while ( (k < guessAmount) && (k <= randomDiceAmount) ){

			if ( log10TmpSum + Math.log10(randomDiceAmount - k + 1.0) >= errorTol ){

				//we add the sum term
				falseProb += Math.pow(10, log10TmpSum);
				
			}

			//via this multiplication we both update the nCk and multiply by p / (1-p)
			log10TmpSum += Math.log10(( (double) (randomDiceAmount - k) / (k + 1) ) * 0.2);

			k += 1;
		}


		exactProb = Math.pow(10, log10TmpSum);
		trueProb = 1.0 - falseProb;

		exactProb = Math.round(exactProb * 100); 
		trueProb = Math.round(trueProb * 100);

		long[] ret = { (long) trueProb, (long) exactProb};

		return ret;
	}


	
	
}
